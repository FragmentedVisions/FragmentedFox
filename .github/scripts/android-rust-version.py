import os
import sys

import yaml

path = os.path.join(os.path.dirname(__file__), "../../taskcluster/kinds/toolchain/rust.yml")
with open(path) as f:
    jobs = yaml.safe_load(f)

for job in jobs.values():
    if not isinstance(job, dict):
        continue
    alias = job.get("run", {}).get("toolchain-alias")
    if isinstance(alias, dict) and alias.get("by-project", {}).get("default") == "linux64-rust-android":
        args = job["run"]["arguments"]
        print(args[args.index("--channel") + 1])
        sys.exit(0)

sys.exit("linux64-rust-android not found in rust.yml")
