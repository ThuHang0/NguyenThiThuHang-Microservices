"""Lab05 native MySQL/SQL Server smoke test. Creates labeled fixtures; retains order history.

Requires prepared target/classes, target/test-classpath.txt, service .env files,
the existing Order migrations and verified Inventory migration. Uses a disposable
RabbitMQ vhost and ports 18081-18084. Never deletes existing business records.
"""
import base64
from datetime import datetime
import json
import hashlib
import os
from pathlib import Path
import socket
import subprocess
import time
import urllib.error
import urllib.request

ROOT = Path(__file__).resolve().parents[1]
PORTS = dict(product=18081, order=18082, customer=18083, inventory=18084)


def main():
    stamp = datetime.now().strftime('%Y%m%d-%H%M%S')
    work = ROOT / 'tmp' / ('lab05-native-' + stamp)
    work.mkdir(parents=True)
    vhost = 'codex-lab05-native-' + stamp
    report = dict(runAt=datetime.now().astimezone().isoformat(), environment='MySQL + SQL Server / real services / isolated RabbitMQ vhost', checks=[], fixtures={})
    processes, logs = {}, []
    java = Path(os.environ.get('JAVA_HOME', r'C:\Program Files\Java\jdk-21.0.12.1')) / 'bin/java.exe'
    auth = base64.b64encode((os.environ.get('LAB05_RABBIT_USER', 'guest') + ':' + os.environ.get('LAB05_RABBIT_PASSWORD', 'guest')).encode()).decode()

    def raw(method, url, body=None, broker=False):
        headers = {'Content-Type': 'application/json'}
        if broker:
            headers['Authorization'] = 'Basic ' + auth
        req = urllib.request.Request(url, data=None if body is None else json.dumps(body).encode(), headers=headers, method=method)
        try:
            res = urllib.request.urlopen(req, timeout=15)
        except urllib.error.HTTPError as error:
            res = error
        with res:
            data = res.read()
            return res.status, json.loads(data) if data else None

    def broker(method, path, body=None):
        code, data = raw(method, os.environ.get('LAB05_RABBIT_MANAGEMENT', 'http://localhost:15672/api/') + path, body, True)
        assert code < 300, ('RabbitMQ', code)
        return data

    def api(service, method, path, body=None, expected=200):
        code, data = raw(method, f'http://localhost:{PORTS[service]}/api/{path}', body)
        assert code == expected, (service, method, path, code, expected)
        return data

    def wait(fn, label):
        deadline = time.monotonic() + 65
        while time.monotonic() < deadline:
            try:
                if fn():
                    return
            except (OSError, AssertionError):
                pass
            time.sleep(.3)
        raise TimeoutError(label)

    def check(key, valid):
        report['checks'].append(dict(id=key, passed=bool(valid)))
        assert valid, key
        print(key + ': PASS', flush=True)

    def start(name):
        folder = ROOT / f'backend/{name}-service'
        env = dict(os.environ)
        env_file = folder / '.env'
        for line in (env_file.read_text(encoding='utf-8-sig').splitlines() if env_file.exists() else []):
            if '=' in line and not line.lstrip().startswith('#'):
                key, value = line.split('=', 1)
                env[key.strip()] = value.strip().strip('"').strip("'")
        env['SPRING_RABBITMQ_USERNAME'] = os.environ.get('LAB05_RABBIT_USER', 'guest')
        env['SPRING_RABBITMQ_PASSWORD'] = os.environ.get('LAB05_RABBIT_PASSWORD', 'guest')
        cp = str(folder / 'target/classes') + ';' + (folder / 'target/test-classpath.txt').read_text().strip()
        flags = [str(java), '-cp', cp, f'com.example.{name}_service.{name.title()}ServiceApplication', f'--server.port={PORTS[name]}',
                 '--spring.jpa.hibernate.ddl-auto=validate', '--spring.jpa.show-sql=false', '--spring.sql.init.mode=never',
                 '--spring.rabbitmq.host=localhost', '--spring.rabbitmq.port=5672', f'--spring.rabbitmq.virtual-host={vhost}',
                 '--spring.rabbitmq.listener.simple.auto-startup=false', '--app.stock.consumer.enabled=true', '--app.stock.results-consumer.enabled=true',
                 '--services.product.url=http://localhost:18081', '--services.customer.url=http://localhost:18083', '--services.inventory.url=http://localhost:18084']
        log = open(work / f'{name}.log', 'a', encoding='utf-8')
        logs.append(log)
        processes[name] = subprocess.Popen(flags, cwd=folder, env=env, stdout=log, stderr=subprocess.STDOUT, creationflags=getattr(subprocess, 'CREATE_NO_WINDOW', 0))
        endpoint = dict(product='products', customer='customers', inventory='stock-items', order='orders')[name]
        def ready():
            if processes[name].poll() is not None:
                raise RuntimeError(name + ' exited; see ' + str(work / f'{name}.log'))
            return api(name, 'GET', endpoint) is not None
        wait(ready, name + ' startup; see ' + str(work / f'{name}.log'))

    def order(oid):
        return api('order', 'GET', f'orders/{oid}')

    def status(oid, value, expected=200):
        return api('order', 'PATCH', f'orders/{oid}/status', {'status': value}, expected)

    created_vhost = False
    try:
        for port in PORTS.values():
            with socket.socket() as sock:
                assert sock.connect_ex(('127.0.0.1', port)) != 0, f'Port occupied: {port}'
        broker('PUT', 'vhosts/' + vhost, {})
        created_vhost = True
        for name in ['product', 'customer', 'inventory', 'order']:
            start(name)
        check('N01_NATIVE_SCHEMA_VALIDATE', True)
        previous = {row['id']: hashlib.sha256(json.dumps(row, sort_keys=True).encode()).hexdigest()
                    for row in api('order', 'GET', 'orders')}
        # Deactivate only the exact synthetic records from the interrupted prior run.
        old_tag = 'LAB05-TEST-20261217-232857'
        for row in api('product', 'GET', 'products'):
            if row['sku'] == old_tag and row['name'] == old_tag and row['active']:
                api('product', 'PUT', f"products/{row['id']}", {**row, 'active': False})
        for row in api('customer', 'GET', 'customers?q=' + old_tag)['content']:
            if row['fullName'] == old_tag and row['email'] == old_tag.lower() + '@example.invalid' and row['active']:
                api('customer', 'DELETE', f"customers/{row['id']}", expected=204)
        tag = 'LAB05-TEST-' + stamp
        cat = api('product', 'POST', 'categories', {'name': tag}, 201)['id']
        report['fixtures'].update(label=tag, categoryId=cat)
        brand = api('product', 'POST', 'brands', {'name': tag}, 201)['id']
        report['fixtures']['brandId'] = brand
        pid = api('product', 'POST', 'products', dict(name=tag, sku=tag, price=19990000, quantity=0, active=True, categoryId=cat, brandId=brand), 201)['id']
        report['fixtures']['productId'] = pid
        # Timestamp-derived synthetic contact; no real customer is modified.
        phone = '09' + str(int(time.time()))[-8:]
        cid = api('customer', 'POST', 'customers', dict(fullName=tag, phone=phone, email=tag.lower()+'@example.invalid', active=True), 201)['id']
        report['fixtures']['customerId'] = cid
        aid = api('customer', 'POST', f'customers/{cid}/addresses', dict(recipientName=tag, phone=phone, addressLine='LAB05 synthetic test address', ward='Test', province='Test'), 201)['id']
        api('inventory', 'POST', 'stock-items', dict(productId=pid, onHand=20, active=True), 201)
        report['fixtures'].update(label=tag, productId=pid, categoryId=cat, brandId=brand, customerId=cid, addressId=aid)
        check('N02_NATIVE_FIXTURES', True)
        payload = dict(customerId=cid, addressId=aid, note=tag, items=[dict(productId=pid, quantity=2)])
        stock = lambda: api('inventory', 'GET', f'stock-items/{pid}')
        api('order', 'POST', 'orders', {**payload, 'items': [dict(productId=pid, quantity=21)]}, 409)
        check('N03_NO_OVERSELL', stock()['onHand'] == 20 and stock()['reserved'] == 0)
        cancelled = api('order', 'POST', 'orders', payload, 201)['id']
        report['fixtures']['cancelledOrderId'] = cancelled
        wait(lambda: order(cancelled)['inventoryStatus'] == 'DEDUCTED', 'native deduction')
        check('N04_RABBIT_DEDUCTION', stock()['onHand'] == 18)
        status(cancelled, 'CANCELLED')
        wait(lambda: order(cancelled)['inventoryStatus'] == 'RELEASED' and stock()['onHand'] == 20, 'native restoration')
        check('N05_CANCEL_RESTORE', order(cancelled)['paymentStatus'] == 'CANCELLED')
        oid = api('order', 'POST', 'orders', {**payload, 'items': [dict(productId=pid, quantity=1)]}, 201)['id']
        report['fixtures']['completedOrderId'] = oid
        wait(lambda: order(oid)['inventoryStatus'] == 'DEDUCTED', 'COD stock result')
        status(oid, 'CONFIRMED'); status(oid, 'SHIPPING')
        status(oid, 'COMPLETED', 409)
        api('order', 'POST', f'orders/{oid}/payment/cod', {'amount': 1}, 409)
        check('N06_COD_GUARDS', order(oid)['paymentStatus'] == 'UNPAID')
        paid = api('order', 'POST', f'orders/{oid}/payment/cod', {'amount': 19990000})
        completed = status(oid, 'COMPLETED')
        check('N07_COD_COMPLETE', completed['status'] == 'COMPLETED' and completed['paymentStatus'] == 'PAID' and completed['paidAmount'] == 19990000)
        replay = api('order', 'POST', f'orders/{oid}/payment/cod', {'amount': 19990000})
        again = status(oid, 'COMPLETED')
        check('N08_IDEMPOTENCY', replay['paidAt'] == paid['paidAt'] and again['completedAt'] == completed['completedAt'])
        status(oid, 'CANCELLED', 400)
        api('order', 'DELETE', f'orders/{oid}', expected=409)
        check('N09_HISTORY_PROTECTION', stock()['onHand'] == 19 and stock()['reserved'] == 0)
        processes['order'].terminate(); processes['order'].wait(20); start('order')
        persisted = order(oid)
        check('N10_SQLSERVER_RESTART_PERSISTENCE', persisted['paidAt'] == paid['paidAt'] and persisted['completedAt'] == completed['completedAt'] and persisted['inventoryStatus'] == 'DEDUCTED')
        after = {row['id']: hashlib.sha256(json.dumps(row, sort_keys=True).encode()).hexdigest()
                 for row in api('order', 'GET', 'orders')}
        check('N12_EXISTING_ORDERS_UNCHANGED', all(after.get(key) == value for key, value in previous.items()))
        report['existingOrdersPreserved'] = len(previous)
        # Keep auditable orders, but hide the synthetic catalog/customer/stock from sale.
        api('inventory', 'DELETE', f'stock-items/{pid}', expected=204)
        api('customer', 'DELETE', f'customers/{cid}', expected=204)
        product = api('product', 'GET', f'products/{pid}')
        api('product', 'PUT', f'products/{pid}', {**product, 'active': False})
        report['fixtures'].update(finalStock=19, reserved=0, paidAmount=19990000, deactivated=True, retainedOrders=True)
        check('N11_FIXTURE_DEACTIVATION', not stock()['active'])
        report['passed'] = True
    except Exception as error:
        report.update(passed=False, error=type(error).__name__ + ': ' + str(error))
        raise
    finally:
        for process in processes.values():
            if process.poll() is None:
                process.terminate(); process.wait(20)
        for log in logs:
            log.close()
        if created_vhost:
            broker('DELETE', 'vhosts/' + vhost)
        (work / 'report.json').write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding='utf-8')
        print('Report: ' + str(work / 'report.json'), flush=True)


if __name__ == '__main__':
    main()
