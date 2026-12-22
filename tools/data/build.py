"""Writes all generated game files. Run from anywhere: python tools/data/build.py"""
import importlib.util, sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
import lib  # noqa: E402
import settings_docs  # noqa: E402
from features.guide_pages import PAGES, SERVER_SETTINGS  # noqa: E402

for f in sorted((HERE / "features").glob("*.py")):
    spec = importlib.util.spec_from_file_location(f"feature_{f.stem}", f)
    spec.loader.exec_module(importlib.util.module_from_spec(spec))
settings_docs.write(lib.LANG, PAGES, SERVER_SETTINGS)
if "--docs-only" not in sys.argv:
    lib.write()
    # Last, because these models take the place of simpler ones that the features write.
    sys.path.insert(0, str(HERE.parent))
    import build_3d_models
    build_3d_models.build_all()
