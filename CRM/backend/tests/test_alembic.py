"""P5 验收 1：Alembic 迁移链与 create_all 等价。"""

import os
import subprocess
import sys
from pathlib import Path

from sqlalchemy import create_engine, inspect

BACKEND = Path(__file__).resolve().parents[1]


def test_alembic_upgrade_builds_full_schema(tmp_path):
    db_path = tmp_path / "alembic_test.db"
    env = {**os.environ, "DATABASE_URL": f"sqlite:///{db_path.as_posix()}"}
    r = subprocess.run(
        [sys.executable, "-m", "alembic", "upgrade", "head"],
        cwd=BACKEND, env=env, capture_output=True, text=True,
    )
    assert r.returncode == 0, r.stderr

    alembic_tables = set(inspect(create_engine(f"sqlite:///{db_path.as_posix()}")).get_table_names())
    alembic_tables.discard("alembic_version")

    from app.db.base import Base
    import app.models  # noqa: F401

    ref_path = tmp_path / "ref.db"
    Base.metadata.create_all(create_engine(f"sqlite:///{ref_path.as_posix()}"))
    createall_tables = set(inspect(create_engine(f"sqlite:///{ref_path.as_posix()}")).get_table_names())

    assert alembic_tables == createall_tables, alembic_tables ^ createall_tables
    assert len(alembic_tables) == 24  # R14 +crm_team_requests；R15 +sys_roles/sys_role_permissions
