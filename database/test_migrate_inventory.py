import copy
import importlib.util
from pathlib import Path
import sys
import tempfile
import unittest
from unittest.mock import patch

SPEC=importlib.util.spec_from_file_location("migration",Path(__file__).with_name("migrate_inventory.py"))
m=importlib.util.module_from_spec(SPEC); SPEC.loader.exec_module(m)

class MigrationTests(unittest.TestCase):
    def run_migration(self, snapshot, target_count="0", migrated="0", changed=False):
        root=m.ROOT
        (root/"tmp").mkdir(exist_ok=True)
        with tempfile.TemporaryDirectory(dir=root/"tmp") as folder:
            fake=Path(folder);(fake/"database").mkdir()
            (fake/"database/inventory_db.sql").write_text("CREATE DATABASE IF NOT EXISTS inventory_db;",encoding="utf-8")
            statements=[]
            def sql(exe,cfg,text):
                statements.append(text)
                if "SELECT COUNT(*) FROM inventory_db.inventory_migrations" in text: return migrated
                if "SELECT (SELECT COUNT(*)" in text: return target_count
                return ""
            next_snapshot=copy.deepcopy(snapshot)
            if changed: next_snapshot["products"][0]["onHand"]+=1
            with patch.object(m,"ROOT",fake),patch.object(m,"mysql",side_effect=sql),patch.object(m,"dotenv",return_value={}),patch.object(m,"port_open",return_value=False),patch.object(m,"request",return_value=[]),patch.object(m,"source",side_effect=[snapshot,next_snapshot]),patch.object(sys,"argv",["migration"]):
                try: m.main()
                except RuntimeError as ex: return statements,str(ex)
            return statements,None
    def fixture(self):
        return dict(products=[dict(id=1,onHand=20,active=1)],orders=[
            dict(orderId=7,deducted=1,cancelled=0,processedAt="2026-12-01 09:00:00",restoredAt=None),
            dict(orderId=8,deducted=1,cancelled=1,processedAt="2026-12-01 09:00:00",restoredAt="2026-12-02 09:00:00")],
            items=[dict(orderId=7,productId=1,quantity=2),dict(orderId=8,productId=1,quantity=3)])
    def test_preserves_quantities_ids_items_and_both_statuses_in_one_transaction(self):
        statements,error=self.run_migration(self.fixture());self.assertIsNone(error)
        write=statements[-1]
        self.assertTrue(write.startswith("START TRANSACTION;"));self.assertTrue(write.endswith("COMMIT;"))
        self.assertIn("VALUES(1,20,0,1)",write)
        self.assertIn("VALUES(7,'DEDUCTED'",write);self.assertIn("VALUES(8,'RELEASED'",write)
        self.assertIn("VALUES(7,1,2)",write);self.assertIn("VALUES(8,1,3)",write)
        self.assertNotIn("UPDATE product_db",write);self.assertNotIn("DELETE",write)
    def test_rerun_does_not_reset_live_inventory(self):
        statements,error=self.run_migration(self.fixture(),migrated="1");self.assertIsNone(error)
        self.assertFalse(any("INSERT" in sql for sql in statements))
    def test_nonempty_target_is_not_overwritten(self):
        statements,error=self.run_migration(self.fixture(),target_count="1")
        self.assertIn("không ghi đè",error);self.assertFalse(any("INSERT" in sql for sql in statements))
    def test_source_change_after_snapshot_aborts_without_inserts(self):
        statements,error=self.run_migration(self.fixture(),changed=True)
        self.assertIn("Nguồn thay đổi",error);self.assertFalse(any("INSERT" in sql for sql in statements))

if __name__=="__main__":unittest.main()
