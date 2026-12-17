"""Offline stock cutover. Stdlib only; never consumes/purges RabbitMQ messages.
Run from repo root: python database/migrate_inventory.py
Backups stay under ignored tmp/, not in Git. Each service still owns its database;
this one-time offline tool is separate from all running application services.
"""
import argparse
import base64
from datetime import datetime
import hashlib
import json
import os
from pathlib import Path
import socket
import subprocess
import urllib.error
import urllib.parse
import urllib.request

ROOT = Path(__file__).resolve().parents[1]
KEY = "product-stock-v1"

def dotenv(service):
    values = {}
    p = ROOT / "backend" / service / ".env"
    if p.exists():
        for line in p.read_text(encoding="utf-8-sig").splitlines():
            line = line.strip()
            if line and not line.startswith("#") and "=" in line:
                k, v = line.split("=", 1)
                values[k.strip()] = v.strip().strip("\"'")
    values.update(os.environ)
    return values

def settings(values, prefix, default_db):
    url = values.get(prefix + "URL", "jdbc:mysql://localhost:3306/" + default_db)
    parsed = urllib.parse.urlsplit(url.removeprefix("jdbc:"))
    if parsed.scheme != "mysql" or parsed.path.strip("/") != default_db:
        raise RuntimeError("Kiểm tra URL database " + default_db + ": công cụ chỉ chuyển đúng database đã chốt")
    return dict(host=parsed.hostname or "localhost", port=parsed.port or 3306,
                user=values.get(prefix + "USER", "root"), password=values.get(prefix + "PASSWORD", ""))

def mysql(exe, cfg, sql):
    env = dict(os.environ, MYSQL_PWD=cfg["password"])
    result = subprocess.run([exe, "--default-character-set=utf8mb4", "--batch", "--raw", "--skip-column-names",
        "--host=" + cfg["host"], "--port=" + str(cfg["port"]), "--user=" + cfg["user"]],
        input=sql, text=True, encoding="utf-8", capture_output=True, env=env, timeout=60)
    if result.returncode:
        raise RuntimeError("MySQL không thực hiện được thao tác chuyển kho; transaction chưa commit sẽ rollback")
    return result.stdout.strip()

def rows(exe, cfg, query):
    text = mysql(exe, cfg, query)
    return [json.loads(line) for line in text.splitlines() if line.strip()]

def request(url, auth=None):
    headers = {} if auth is None else {"Authorization": "Basic " + base64.b64encode(auth.encode()).decode()}
    with urllib.request.urlopen(urllib.request.Request(url, headers=headers), timeout=10) as r:
        return json.load(r)

def port_open(port):
    with socket.socket() as s:
        s.settimeout(1)
        return s.connect_ex(("127.0.0.1", port)) == 0

def positive(value):
    if type(value) is not int or value < 1:
        raise RuntimeError("ID hoặc số lượng snapshot không hợp lệ")
    return value

def timestamp(value):
    return datetime.fromisoformat(value).strftime("%Y-%m-%d %H:%M:%S.%f")

def source(exe, cfg):
    products = rows(exe, cfg, "SELECT JSON_OBJECT('id',id,'onHand',quantity,'active',IF(active,1,0)) FROM product_db.products ORDER BY id;")
    has_history = mysql(exe, cfg, "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='product_db' AND table_name='processed_stock_orders';") == "1"
    orders = rows(exe,cfg,"SELECT JSON_OBJECT('orderId',order_id,'deducted',IF(deducted,1,0),'cancelled',IF(cancelled,1,0),'processedAt',processed_at,'restoredAt',restored_at) FROM product_db.processed_stock_orders ORDER BY order_id;") if has_history else []
    has_items = mysql(exe,cfg,"SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='product_db' AND table_name='processed_stock_order_items';") == "1"
    items = rows(exe,cfg,"SELECT JSON_OBJECT('orderId',order_id,'productId',product_id,'quantity',quantity) FROM product_db.processed_stock_order_items ORDER BY order_id,product_id;") if has_items else []
    return dict(products=products, orders=orders, items=items)

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--mysql", default="C:/xampp/mysql/bin/mysql.exe")
    parser.add_argument("--order-api", default="http://localhost:8082/api/orders")
    args = parser.parse_args()
    product_env, inventory_env = dotenv("product-service"), dotenv("inventory-service")
    old = settings(product_env,"MYSQL_","product_db")
    new = settings(inventory_env,"INVENTORY_MYSQL_","inventory_db")
    mysql(args.mysql,new,(ROOT/"database/inventory_db.sql").read_text(encoding="utf-8"))
    if mysql(args.mysql,new,"SELECT COUNT(*) FROM inventory_db.inventory_migrations WHERE migration_key='"+KEY+"' AND verified=1;") == "1":
        print("Đã chuyển kho trước đó; không nạp lại hoặc ghi đè tồn đang vận hành.")
        return
    for port in (8081,8082):
        if port_open(port) and not request(f"http://localhost:{port}/api/maintenance").get("maintenance"):
            raise RuntimeError(f"Dừng service {port} hoặc bật --app.maintenance=true trước khi chuyển kho")
    if port_open(8084):
        raise RuntimeError("Dừng Inventory 8084 trước khi chuyển dữ liệu")
    auth = inventory_env.get("RABBITMQ_USER","guest") + ":" + inventory_env.get("RABBITMQ_PASSWORD","guest")
    host = inventory_env.get("RABBITMQ_HOST","localhost")
    queues = request(f"http://{host}:15672/api/queues/%2F", auth)
    queue_state = [{k:q.get(k,0) for k in ("name","messages_ready","messages_unacknowledged","consumers")}
                   for q in queues if q["name"] in ("hangmobile.stock.queue","hangmobile.stock.restore.queue")]
    if any(q["consumers"] or q["messages_unacknowledged"] for q in queue_state):
        raise RuntimeError("Consumer cũ chưa dừng hoặc còn message chưa ACK; không chuyển kho")
    if mysql(args.mysql,new,"SELECT (SELECT COUNT(*) FROM inventory_db.stock_items)+(SELECT COUNT(*) FROM inventory_db.processed_stock_orders);") != "0":
        raise RuntimeError("Inventory đã có dữ liệu nhưng chưa có dấu bàn giao; không ghi đè. Cần đối chiếu trước")
    snapshot = source(args.mysql,old)
    original = json.dumps(snapshot,sort_keys=True,ensure_ascii=False)
    digest = hashlib.sha256(original.encode()).hexdigest()
    for p in snapshot["products"]:
        positive(p["id"])
        if type(p["onHand"]) is not int or not 0 <= p["onHand"] <= 2147483647:
            raise RuntimeError("Tồn nguồn không hợp lệ")
    grouped = {}
    for item in snapshot["items"]:
        positive(item["orderId"]); positive(item["productId"]); positive(item["quantity"])
        if item["quantity"] > 1000: raise RuntimeError("Chi tiết nguồn vượt giới hạn DTO")
        grouped.setdefault(item["orderId"],[]).append(item)
    for o in snapshot["orders"]:
        positive(o["orderId"])
        if not (o["deducted"] or o["cancelled"]): raise RuntimeError("Trạng thái lịch sử nguồn chưa rõ, cần đối soát")
        if o["orderId"] not in grouped:
            # Chỉ lấy ID/số lượng; không lưu tên, điện thoại hoặc địa chỉ của khách.
            order = request(args.order_api.rstrip("/") + "/" + str(o["orderId"]))
            if order.get("id") != o["orderId"] or not order.get("items"): raise RuntimeError("Không bổ sung được snapshot đơn cũ")
            grouped[o["orderId"]] = [dict(orderId=o["orderId"],productId=positive(i["productId"]),quantity=positive(i["quantity"])) for i in order["items"]]
    order_ids = {o["orderId"] for o in snapshot["orders"]}
    if set(grouped) - order_ids: raise RuntimeError("Có chi tiết mồ côi trong lịch sử nguồn")
    for group in grouped.values():
        if len(group) > 100 or len({i["productId"] for i in group}) != len(group) or any(i["quantity"] > 1000 for i in group):
            raise RuntimeError("Chi tiết nguồn bị lặp hoặc vượt giới hạn")
    backup = ROOT/"tmp"/("inventory-cutover-"+datetime.now().strftime("%Y%m%d-%H%M%S-%f"))
    backup.mkdir(parents=True)
    (backup/"snapshot.json").write_text(json.dumps(dict(source=snapshot, importedItems=grouped, queues=queue_state,sha256=digest),ensure_ascii=False,indent=2),encoding="utf-8")
    if json.dumps(source(args.mysql,old),sort_keys=True,ensure_ascii=False) != original:
        raise RuntimeError("Nguồn thay đổi sau snapshot; hủy chuyển kho")
    sql = ["START TRANSACTION;"]
    for p in snapshot["products"]:
        sql.append(f"INSERT INTO inventory_db.stock_items(product_id,on_hand,reserved,active) VALUES({p['id']},{p['onHand']},0,{int(bool(p['active']))});")
    for o in snapshot["orders"]:
        state = "RELEASED" if o["cancelled"] else "DEDUCTED"
        created = timestamp(o["processedAt"])
        updated = timestamp(o["restoredAt"]) if o["restoredAt"] else created
        sql.append(f"INSERT INTO inventory_db.processed_stock_orders(order_id,status,processed_at,updated_at) VALUES({o['orderId']},'{state}','{created}','{updated}');")
    count_items = 0
    for group in grouped.values():
        for i in group:
            count_items += 1
            sql.append(f"INSERT INTO inventory_db.processed_stock_order_items(order_id,product_id,quantity) VALUES({i['orderId']},{i['productId']},{i['quantity']});")
    count, total, orders = len(snapshot["products"]),sum(p["onHand"] for p in snapshot["products"]),len(snapshot["orders"])
    verified = f"((SELECT COUNT(*) FROM inventory_db.stock_items)={count} AND (SELECT COALESCE(SUM(on_hand),0) FROM inventory_db.stock_items)={total} AND (SELECT COALESCE(SUM(reserved),0) FROM inventory_db.stock_items)=0 AND (SELECT COUNT(*) FROM inventory_db.processed_stock_orders)={orders} AND (SELECT COUNT(*) FROM inventory_db.processed_stock_order_items)={count_items})"
    sql.append(f"INSERT INTO inventory_db.inventory_migrations VALUES('{KEY}','{digest}',{count},{total},{orders},{count_items},NOW(6),{verified});")
    sql.append("COMMIT;")
    mysql(args.mysql,new,"\n".join(sql))
    report = dict(stockCount=count,totalOnHand=total,orderCount=orders,itemCount=count_items,sha256=digest,queuesUntouched=queue_state)
    (backup/"verification.json").write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding="utf-8")
    print(json.dumps(report,ensure_ascii=False))
    print("Snapshot và đối chiếu:", backup)
    print("Nguồn Product được giữ nguyên. Không purge, lấy ra hoặc phát lại message trong thao tác chuyển.")

if __name__ == "__main__":
    try: main()
    except Exception as ex:
        print("DỪNG CHUYỂN KHO:", str(ex))
        raise SystemExit(1)
