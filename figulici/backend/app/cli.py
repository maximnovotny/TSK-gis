"""Operations CLI:  python -m app.cli <command>

  migrate            apply Alembic migrations (alembic upgrade head)
  bootstrap          migrate + create admin from env + seed demo data if SEED_DEMO_DATA=true
  seed [--orders]    seed demo catalog (only into an empty DB) [and demo orders]
  create-admin       create/reset an administrator (password from prompt or ADMIN_PASSWORD)
  backup             consistent DB snapshot + media archive into BACKUP_DIR (keeps BACKUP_KEEP)
  remove-demo        archive demo products and delete DEMO orders before going live
"""

from __future__ import annotations

import argparse
import getpass
import logging
import os
import shutil
import sqlite3
import subprocess
import sys
import tarfile
from datetime import UTC, datetime
from pathlib import Path

from alembic.config import Config
from sqlalchemy import delete, select, update

from alembic import command
from app.core.config import BACKEND_DIR, get_settings
from app.core.db import session_factory
from app.core.security import hash_password

log = logging.getLogger("figulici.cli")


def migrate() -> None:
    cfg = Config(str(BACKEND_DIR / "alembic.ini"))
    cfg.set_main_option("script_location", str(BACKEND_DIR / "alembic"))
    command.upgrade(cfg, "head")


def ensure_admin(username: str, password: str, reset: bool = False) -> str:
    from app.admin.models import AdminUser

    if len(password) < 10:
        raise SystemExit("Heslo musí mít alespoň 10 znaků.")
    with session_factory()() as db:
        user = db.scalar(select(AdminUser).where(AdminUser.username == username))
        if user is None:
            db.add(AdminUser(username=username, password_hash=hash_password(password)))
            db.commit()
            return "created"
        if reset:
            user.password_hash = hash_password(password)
            db.commit()
            return "reset"
        return "exists"


def bootstrap() -> None:
    from app.admin.models import AdminUser
    from app.seed import seed_catalog, seed_demo_orders

    settings = get_settings()
    migrate()
    with session_factory()() as db:
        has_admin = db.scalar(select(AdminUser.id).limit(1)) is not None
    if not has_admin and settings.admin_username and settings.admin_password:
        print(f"admin '{settings.admin_username}':", ensure_admin(settings.admin_username, settings.admin_password))
    elif not has_admin:
        print("WARNING: no administrator – set ADMIN_USERNAME/ADMIN_PASSWORD or run `python -m app.cli create-admin`")
    if settings.seed_demo_data:
        with session_factory()() as db:
            seeded = seed_catalog(db)
            orders = seed_demo_orders(db) if seeded else 0
            db.commit()
        print(f"demo data: catalog={'seeded' if seeded else 'kept'}, demo orders={orders}")


def seed(with_orders: bool) -> None:
    from app.seed import seed_catalog, seed_demo_orders

    with session_factory()() as db:
        seeded = seed_catalog(db)
        orders = seed_demo_orders(db) if with_orders else 0
        db.commit()
    print(f"catalog={'seeded' if seeded else 'already present'}, demo orders={orders}")


def backup() -> Path:
    settings = get_settings()
    stamp = datetime.now(UTC).strftime("%Y%m%d-%H%M%S")
    target = settings.backup_dir / stamp
    target.mkdir(parents=True, exist_ok=True)
    url = settings.database_url
    if url.startswith("sqlite:///"):
        src = sqlite3.connect(url.removeprefix("sqlite:///"))
        dst = sqlite3.connect(target / "figulici.db")
        with dst:
            src.backup(dst)  # consistent online snapshot
        src.close()
        dst.close()
    elif url.startswith("postgresql"):
        pg_url = url.replace("postgresql+psycopg://", "postgresql://")
        with open(target / "figulici.sql", "wb") as fh:
            subprocess.run(["pg_dump", "--no-owner", pg_url], check=True, stdout=fh)  # noqa: S603, S607
    else:
        raise SystemExit(f"Unsupported database for backup: {url.split(':')[0]}")
    if settings.media_root.exists():
        with tarfile.open(target / "media.tar.gz", "w:gz") as tar:
            tar.add(settings.media_root, arcname="media")
    snapshots = sorted(p for p in settings.backup_dir.iterdir() if p.is_dir())
    for old in snapshots[: max(0, len(snapshots) - settings.backup_keep)]:
        shutil.rmtree(old)
    print(f"backup written to {target}")
    return target


def remove_demo() -> None:
    from app.catalog.models import Product
    from app.orders.models import Order

    with session_factory()() as db:
        archived = db.execute(update(Product).where(Product.is_demo.is_(True)).values(status="archived")).rowcount
        deleted = db.execute(delete(Order).where(Order.is_demo.is_(True))).rowcount
        db.commit()
    print(f"archived demo products: {archived}, deleted demo orders: {deleted}")


def main(argv: list[str] | None = None) -> None:
    logging.basicConfig(level=logging.INFO)
    parser = argparse.ArgumentParser(prog="python -m app.cli", description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = parser.add_subparsers(dest="cmd", required=True)
    sub.add_parser("migrate")
    sub.add_parser("bootstrap")
    p_seed = sub.add_parser("seed")
    p_seed.add_argument("--orders", action="store_true", help="also create DEMO orders")
    p_admin = sub.add_parser("create-admin")
    p_admin.add_argument("--username", required=True)
    p_admin.add_argument("--reset", action="store_true", help="reset password of an existing admin")
    sub.add_parser("backup")
    sub.add_parser("remove-demo")
    args = parser.parse_args(argv)

    if args.cmd == "migrate":
        migrate()
    elif args.cmd == "bootstrap":
        bootstrap()
    elif args.cmd == "seed":
        seed(args.orders)
    elif args.cmd == "create-admin":
        password = os.environ.get("ADMIN_PASSWORD") or getpass.getpass("Heslo: ")
        print(ensure_admin(args.username, password, reset=args.reset))
    elif args.cmd == "backup":
        backup()
    elif args.cmd == "remove-demo":
        remove_demo()


if __name__ == "__main__":
    main(sys.argv[1:])
