"""Lab05: four real services, isolated H2 databases and a disposable RabbitMQ vhost.

Prepare each backend with Maven test + dependency:build-classpath (test scope,
target/test-classpath.txt). Requires local RabbitMQ Management and JDK 21.
No application .env or live database is changed. --keep-running leaves fixtures
available for UI review until <run-dir>/stop is created or Ctrl+C is pressed.
"""
import argparse
import base64
from datetime import datetime
from decimal import Decimal
import json
import os
from pathlib import Path
import socket
import subprocess
import time
import urllib.error
import urllib.parse
import urllib.request

ROOT = Path(__file__).resolve().parents[1]
PORTS = dict(product=18081, order=18082, customer=18083, inventory=18084)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--keep-running", action="store_true")
    args = parser.parse_args()
    java = Path(os.environ.get("JAVA_HOME", r"C:\Program Files\Java\jdk-21.0.12.1")) / "bin/java.exe"
    if not java.exists():
        raise RuntimeError("Set JAVA_HOME to JDK 21 before running")
    for name, port in PORTS.items():
        with socket.socket() as sock:
            if sock.connect_ex(("127.0.0.1", port)) == 0:
                raise RuntimeError(f"Port {port} is occupied; {name} was not started")
        if not (ROOT / f"backend/{name}-service/target/test-classpath.txt").exists():
            raise RuntimeError(f"Prepare Maven test-classpath.txt for {name} first")
    stamp = datetime.now().strftime("%Y%m%d-%H%M%S")
    work = ROOT / "tmp" / f"lab05-system-{stamp}"
    work.mkdir(parents=True)
    vhost = "codex-lab05-system-" + stamp
    broker_url = os.environ.get("LAB05_RABBIT_MANAGEMENT", "http://localhost:15672/api/")
    auth = base64.b64encode((os.environ.get("LAB05_RABBIT_USER", "guest") + ":" +
                            os.environ.get("LAB05_RABBIT_PASSWORD", "guest")).encode()).decode()
    checks, processes, logs = [], {}, []
    report = dict(commit=subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=ROOT, text=True).strip(),
                  runAt=datetime.now().astimezone().isoformat(), environment="4 services / H2 / RabbitMQ isolated vhost",
                  liveDatabasesTouched=False, checks=checks)

    def check(key, ok, detail):
        checks.append(dict(id=key, passed=bool(ok), detail=detail))
        if not ok:
            raise AssertionError(key + ": " + detail)

    def raw(method, url, body=None, headers=None):
        data = json.dumps(body).encode("utf-8") if body is not None else None
        request = urllib.request.Request(url, data=data, method=method,
                                         headers={"Content-Type": "application/json", **(headers or {})})
        try:
            response = urllib.request.urlopen(request, timeout=12)
        except urllib.error.HTTPError as error:
            response = error
        with response:
            content = response.read()
            return response.status, json.loads(content) if content else None

    def api(name, method, path, body=None, expected=200):
        status, data = raw(method, f"http://localhost:{PORTS[name]}/api/" + path, body)
        if status != expected:
            raise AssertionError(f"{name} {method} {path}: HTTP {status}, expected {expected}")
        return data

    def broker(method, path, body=None):
        status, data = raw(method, broker_url + path, body, {"Authorization": "Basic " + auth})
        if status >= 300:
            raise RuntimeError("RabbitMQ Management rejected test setup/cleanup: " + str(status))
        return data

    def wait(condition, name, seconds=60):
        until = time.monotonic() + seconds
        while time.monotonic() < until:
            try:
                if condition():
                    return
            except (OSError, AssertionError):
                pass
            time.sleep(.3)
        raise TimeoutError(name)

    def start(name, results=True):
        folder = ROOT / f"backend/{name}-service"
        classpath = str(folder / "target/classes") + ";" + (folder / "target/test-classpath.txt").read_text().strip()
        flags = [str(java), "-cp", classpath, f"com.example.{name}_service.{name.title()}ServiceApplication",
                 f"--server.port={PORTS[name]}",
                 f"--spring.datasource.url=jdbc:h2:file:{(work/name).as_posix()};MODE=MySQL;DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=10000",
                 "--spring.datasource.driver-class-name=org.h2.Driver", "--spring.datasource.username=sa",
                 "--spring.datasource.password=", "--spring.jpa.hibernate.ddl-auto=update", "--spring.jpa.show-sql=false",
                 f"--spring.rabbitmq.virtual-host={vhost}",
                 f"--spring.rabbitmq.username={os.environ.get('LAB05_RABBIT_USER', 'guest')}",
                 f"--spring.rabbitmq.password={os.environ.get('LAB05_RABBIT_PASSWORD', 'guest')}",
                 "--spring.rabbitmq.listener.simple.auto-startup=false",
                 "--spring.rabbitmq.host=localhost", "--spring.rabbitmq.port=5672",
                 "--services.product.url=http://localhost:18081", "--services.customer.url=http://localhost:18083",
                 "--services.inventory.url=http://localhost:18084"]
        if name == "inventory":
            flags += ["--app.stock.consumer.enabled=true", "--spring.jpa.defer-datasource-initialization=true",
                      "--spring.sql.init.mode=always", f"--spring.sql.init.data-locations=file:{(work/'migration.sql').as_posix()}"]
        elif name == "order":
            flags += [f"--app.stock.results-consumer.enabled={str(results).lower()}"]
        log = open(work / f"{name}-{len(logs)}.log", "w", encoding="utf-8")
        logs.append(log)
        processes[name] = subprocess.Popen(flags, cwd=folder, stdout=log, stderr=subprocess.STDOUT,
                                          creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
        endpoint = dict(product="products", customer="customers", inventory="stock-items", order="orders")[name]
        wait(lambda: api(name, "GET", endpoint) is not None, name + " startup")

    def stop(name):
        process = processes.pop(name, None)
        if process and process.poll() is None:
            process.terminate()
            process.wait(20)

    def stock():
        return api("inventory", "GET", "stock-items/1")

    def order(oid):
        return api("order", "GET", f"orders/{oid}")

    def status(oid, value, expected=200):
        return api("order", "PATCH", f"orders/{oid}/status", {"status": value}, expected)

    def publish(key, oid, quantity):
        result = broker("POST", f"exchanges/{vhost}/hangmobile.stock.exchange/publish",
                        dict(properties={"delivery_mode": 2, "content_type": "application/json"}, routing_key=key,
                             payload=json.dumps(dict(orderId=oid, items=[dict(productId=1, quantity=quantity)])), payload_encoding="string"))
        check("MQ_ROUTED_" + key, result["routed"], "Command routed to the isolated queue")

    try:
        broker("PUT", "vhosts/" + vhost, {})
        broker("PUT", "permissions/" + vhost + "/" + urllib.parse.quote(os.environ.get("LAB05_RABBIT_USER", "guest"), safe=""),
               dict(configure=".*", write=".*", read=".*"))
        (work / "migration.sql").write_text("CREATE TABLE IF NOT EXISTS inventory_migrations (migration_key VARCHAR(100) PRIMARY KEY, verified INT);\nMERGE INTO inventory_migrations KEY(migration_key) VALUES('product-stock-v1',1);", encoding="utf-8")
        start("product"); start("customer"); start("inventory"); start("order", False)
        check("START_ALL", True, "Four real services started with four separate H2 databases")
        for endpoint in ["categories", "brands"]:
            item = api("product", "POST", endpoint, {"name": "System test " + endpoint}, 201)
            api("product", "GET", endpoint); api("product", "GET", f"{endpoint}/{item['id']}")
            api("product", "PUT", f"{endpoint}/{item['id']}", {"name": "Updated " + endpoint})
            api("product", "POST", endpoint, {"name": " "}, 400)
            temp = api("product", "POST", endpoint, {"name": "Disposable " + endpoint}, 201)
            api("product", "DELETE", f"{endpoint}/{temp['id']}", expected=204)
            check("CRUD_" + endpoint.upper(), True, "List/detail/create/update/delete and blank-name validation")
        product = dict(name="Phone system test", sku="SYSTEM-001", price=19990000, quantity=0, active=True, categoryId=1, brandId=1)
        api("product", "POST", "products", product, 201)
        api("product", "GET", "products/1"); api("product", "GET", "products")
        api("product", "PUT", "products/1", product)
        api("product", "POST", "products", product, 409)
        api("product", "POST", "products", {**product, "sku": "BAD", "price": -1}, 400)
        temp = api("product", "POST", "products", {**product, "sku": "TEMP", "price": 100.10}, 201)
        api("product", "DELETE", f"products/{temp['id']}", expected=204)
        api("product", "DELETE", "categories/1", expected=409)
        image = dict(productId=1, imageUrl="/phone-blue.svg", altText="System test", sortOrder=0)
        image_id = api("product", "POST", "product-images", image, 201)["id"]
        api("product", "GET", "product-images"); api("product", "GET", f"product-images/{image_id}")
        api("product", "PUT", f"product-images/{image_id}", {**image, "altText": "Updated"})
        api("product", "POST", "product-images", {**image, "imageUrl": "javascript:bad"}, 400)
        api("product", "DELETE", f"product-images/{image_id}", expected=204)
        check("CRUD_PRODUCTS_IMAGES", True, "Product/image CRUD, duplicate SKU, negative price, unsafe image URL and linked-category protection")
        customer = dict(fullName="System test customer", phone="0900000001", email="system@example.com", active=True)
        api("customer", "POST", "customers", customer, 201)
        address = dict(recipientName="System test recipient", phone="0900000001", addressLine="123 Test Road", ward="Test ward", province="Test city")
        api("customer", "POST", "customers/1/addresses", address, 201)
        temp = api("customer", "POST", "customers", {**customer, "phone": "0900000002", "email": None}, 201)
        cid = temp["id"]
        aid = api("customer", "POST", f"customers/{cid}/addresses", address, 201)["id"]
        api("customer", "GET", f"customers/{cid}/addresses/{aid}")
        api("customer", "PUT", f"customers/{cid}/addresses/{aid}", {**address, "ward": "Updated ward"})
        api("customer", "GET", f"customers/1/addresses/{aid}", expected=404)
        api("customer", "DELETE", f"customers/{cid}/addresses/{aid}", expected=204)
        api("customer", "DELETE", f"customers/{cid}", expected=204)
        api("customer", "PUT", f"customers/{cid}", {**customer, "phone": "0900000002", "email": None})
        api("customer", "GET", "customers?q=System&active=true&page=0&size=1")
        api("customer", "POST", "customers", customer, 409)
        api("customer", "POST", "customers", {**customer, "phone": "bad"}, 400)
        check("CRUD_CUSTOMERS_ADDRESSES", True, "CRUD/soft delete/reactivate, search/filter/page, address ownership, duplicate contact and invalid phone")
        api("inventory", "POST", "stock-items", dict(productId=1, onHand=20, active=True), 201)
        api("inventory", "GET", "stock-items?productIds=1&active=true&lowStock=false&page=0&size=1")
        api("inventory", "PUT", "stock-items/1", dict(onHand=20, active=True))
        api("inventory", "PUT", "stock-items/1", dict(onHand=-1, active=True), 400)
        api("inventory", "DELETE", "stock-items/1", expected=204)
        api("inventory", "PUT", "stock-items/1", dict(onHand=20, active=True))
        check("CRUD_STOCK", stock()["available"] == 20, "Stock CRUD/filter/page and nonnegative validation, soft delete then reactivate")
        payload = dict(customerId=1, addressId=1, items=[dict(productId=1, quantity=2)])
        api("order", "POST", "orders", {**payload, "items": [dict(productId=1, quantity=21)]}, 409)
        check("NO_OVERSELL", len(api("order", "GET", "orders")) == 0 and stock()["onHand"] == 20, "Shortage rejects order without stock/order side effects")
        oid = api("order", "POST", "orders", payload, 201)["id"]
        wait(lambda: stock()["onHand"] == 18, "deduction")
        wait(lambda: broker("GET", f"queues/{vhost}/hangmobile.order.stock.queue").get("messages_ready", 0) > 0, "result queued")
        check("CONSUMER_PAUSED", order(oid)["inventoryStatus"] == "RESERVED", "Result waits in durable queue while Order result consumer is disabled")
        status(oid, "CONFIRMED"); status(oid, "SHIPPING", 409)
        stop("order"); start("order", True)
        wait(lambda: order(oid)["inventoryStatus"] == "DEDUCTED", "resume result consumer")
        check("CONSUMER_RESUMED", True, "Restarted Order persisted data and consumed queued result")
        status(oid, "CANCELLED")
        wait(lambda: order(oid)["inventoryStatus"] == "RELEASED" and stock()["onHand"] == 20, "restore")
        publish("stock.deduct", oid, 2); publish("stock.restore", oid, 2)
        time.sleep(1)
        check("CANCEL_AND_DUPLICATE", stock()["onHand"] == 20 and order(oid)["paymentStatus"] == "CANCELLED", "Cancellation restores once; late/duplicate commands do not alter stock")
        cod_id = api("order", "POST", "orders", {**payload, "items": [dict(productId=1, quantity=1)]}, 201)["id"]
        wait(lambda: order(cod_id)["inventoryStatus"] == "DEDUCTED", "COD deduction")
        snapshot = order(cod_id)
        api("customer", "PUT", "customers/1/addresses/1", {**address, "recipientName": "Updated recipient"})
        check("SNAPSHOT_AND_PRICE", order(cod_id)["customerName"] == snapshot["customerName"] and Decimal(str(snapshot["totalAmount"])) == Decimal("19990000"), "Verified Customer snapshot is immutable; total uses Product price")
        status(cod_id, "CONFIRMED"); status(cod_id, "SHIPPING")
        status(cod_id, "COMPLETED", 409)
        api("order", "POST", f"orders/{cod_id}/payment/cod", {"amount": 1}, 409)
        paid = api("order", "POST", f"orders/{cod_id}/payment/cod", {"amount": 19990000})
        completed = status(cod_id, "COMPLETED")
        replay = api("order", "POST", f"orders/{cod_id}/payment/cod", {"amount": 19990000})
        duplicate = status(cod_id, "COMPLETED")
        status(cod_id, "CANCELLED", 400)
        api("order", "DELETE", f"orders/{cod_id}", expected=409)
        check("COD_COMPLETION", completed["status"] == "COMPLETED" and replay["paidAt"] == paid["paidAt"] and duplicate["completedAt"] == completed["completedAt"] and stock()["onHand"] == 19, "Full COD/complete flow; duplicate payment/completion preserve timestamps and stock")
        report["fixtures"] = dict(cancelledOrderId=oid, completedOrderId=cod_id, productId=1, customerId=1, finalStock=19, paidAmount=19990000)
        for name in ["customer", "product", "inventory"]:
            before = len(api("order", "GET", "orders"))
            stop(name)
            error = api("order", "POST", "orders", payload, 503)
            check("UNAVAILABLE_" + name.upper(), "message" in error and len(api("order", "GET", "orders")) == before, "HTTP 503, no new order, safe error when " + name + " is offline")
            start(name)
        check("FINAL_BALANCE", stock()["onHand"] == 19 and stock()["reserved"] == 0, "All successful/cancelled/failed flows reconcile stock")
        report["passed"] = True
        (work / "report.json").write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
        print(json.dumps(dict(report=str((work / 'report.json').relative_to(ROOT)), checks=len(checks), passed=True)), flush=True)
        if args.keep_running:
            print("UI fixtures available; create " + str(work / "stop") + " to finish.", flush=True)
            while not (work / "stop").exists():
                time.sleep(.5)
    except Exception as error:
        report.update(passed=False, error=type(error).__name__ + ": " + str(error))
        (work / "report.json").write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
        raise
    finally:
        for name in list(processes):
            stop(name)
        for log in logs:
            log.close()
        broker("DELETE", "vhosts/" + vhost)
        print("Isolated services stopped; test vhost removed.", flush=True)


if __name__ == "__main__":
    main()
