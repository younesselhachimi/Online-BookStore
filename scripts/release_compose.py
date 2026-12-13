import argparse
import pathlib
import re

import yaml

PRIVATE_SERVICES = {"catalog", "inventory", "order"}
IMAGE_NAMES = {
    "auth": "auth-service",
    "catalog": "catalog-service",
    "inventory": "inventory-service",
    "order": "order-service",
    "gateway": "api-gateway",
}


class Literal(str):
    pass


def literal_block(dumper, value):
    return dumper.represent_scalar("tag:yaml.org,2002:str", value, style="|")


def build(compose_path, owner, tag):
    root = compose_path.parent
    compose = yaml.safe_load(compose_path.read_text(encoding="utf-8"))
    configs = {}

    for name, service in compose["services"].items():
        if "build" in service:
            del service["build"]
            service["image"] = f"ghcr.io/{owner}/bookstore-{IMAGE_NAMES[name]}:{tag}"
        if name in PRIVATE_SERVICES:
            service.pop("ports", None)

        mounts = []
        files = []
        for volume in service.get("volumes", []):
            match = re.fullmatch(r"\./(.+?):(/docker-entrypoint-initdb\.d/[^:]+)(?::ro)?", volume)
            if not match:
                mounts.append(volume)
                continue
            source, target = match.groups()
            config_name = f"{name}-{pathlib.PurePosixPath(target).stem}"
            sql = (root / source).read_text(encoding="utf-8").replace("$", "$$")
            configs[config_name] = {"content": Literal(sql)}
            files.append({"source": config_name, "target": target})
        if files:
            service["volumes"] = mounts
            service["configs"] = files

    compose["configs"] = configs
    return compose


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--compose", default="compose.yaml")
    parser.add_argument("--owner", required=True)
    parser.add_argument("--tag", required=True)
    parser.add_argument("--out", required=True)
    args = parser.parse_args()

    yaml.add_representer(Literal, literal_block, Dumper=yaml.SafeDumper)
    compose = build(pathlib.Path(args.compose), args.owner.lower(), args.tag)
    text = yaml.safe_dump(compose, sort_keys=False, allow_unicode=True, width=120)
    pathlib.Path(args.out).write_text(text, encoding="utf-8")


if __name__ == "__main__":
    main()
