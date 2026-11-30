import pathlib, sys, unittest
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1] / "scripts"))
import importlib.util
spec = importlib.util.spec_from_file_location("validate_avro", pathlib.Path(__file__).resolve().parents[1] / "scripts" / "validate-avro-compat.py")
mod = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mod)

class AvroCompatTest(unittest.TestCase):
    def test_avro_schemas_backward_transitive_valid(self):
        self.assertEqual(mod.validate(), [])

if __name__ == "__main__":
    unittest.main()
