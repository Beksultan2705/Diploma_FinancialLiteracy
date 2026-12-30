"""Runs both experiments on the published and the fixed app code, then draws the figures."""
import os, pathlib, subprocess, sys

here = pathlib.Path(__file__).resolve().parent
env = dict(os.environ, PYTHONUTF8="1", OMP_NUM_THREADS="1", OPENBLAS_NUM_THREADS="1",
           PYTHONWARNINGS="ignore")
for variant in ("published", "patched"):
    for step in ("import appcode; appcode.compile_app()", "import simulate; simulate.main()", "import nlp; nlp.main()"):
        subprocess.run([sys.executable, "-c", step], cwd=here, env=dict(env, VARIANT=variant), check=True)
subprocess.run([sys.executable, "bootstrap_check.py"], cwd=here, env=dict(env, VARIANT="patched"), check=True)
subprocess.run([sys.executable, "figures.py"], cwd=here, env=env, check=True)
