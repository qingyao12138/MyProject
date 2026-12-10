"""遗留库 schema 自愈（黑盒整改期发现的部署问题）。

create_all 时代的库没有 alembic 记录，或版本标记与实际列不齐；
对比 SQLAlchemy 模型补齐缺失的表/列，随后由 alembic 打标纳入管理。
只做「加表/加列」，不删不改——幂等且保守。
"""

from sqlalchemy import inspect, text
from sqlalchemy.engine import Engine

from app.db.base import Base


def sync_schema(engine: Engine) -> list[str]:
    insp = inspect(engine)
    existing_tables = set(insp.get_table_names())
    added: list[str] = []

    for table in Base.metadata.sorted_tables:
        if table.name not in existing_tables:
            try:
                table.create(engine)
            except Exception as exc:  # 单表失败不阻断其余表/列（打印便于排查）
                print(f"[schema_sync] create table {table.name} failed: {exc}")
                continue
            added.append(f"table:{table.name}")
            continue
        existing_cols = {c["name"] for c in insp.get_columns(table.name)}
        for col in table.columns:
            if col.name in existing_cols:
                continue
            col_type = col.type.compile(engine.dialect)
            if col.nullable:
                spec = f"{col_type} NULL"
            else:
                spec = f"{col_type} NOT NULL DEFAULT {_default_for(col, engine)}"
            # 单列失败只跳过该列并打日志，避免一处 ALTER 报错导致后续表全部补不上
            # （历史故障：stage 的 DEFAULT 少引号在 MySQL 报 1054，后续列全部漏补）。
            try:
                with engine.begin() as conn:
                    conn.execute(text(f"ALTER TABLE {table.name} ADD COLUMN {col.name} {spec}"))
            except Exception as exc:
                print(f"[schema_sync] add column {table.name}.{col.name} failed: {exc}")
                continue
            added.append(f"column:{table.name}.{col.name}")
    return added


def _default_for(col, engine: Engine) -> str:
    if col.server_default is not None:
        arg = col.server_default.arg
        # 字符串 server_default（如 crm_deliveries.stage 的 "waiting"）必须补齐引号：
        # server_default="waiting" 的 arg 是裸字符串，直接拼 SQL 会变成
        # `ADD COLUMN stage VARCHAR(20) NOT NULL DEFAULT waiting` → MySQL 把 waiting
        # 当列名解析并报 1054，补列中断。
        if isinstance(arg, str):
            return "'" + arg.replace("'", "''") + "'"
        return str(arg)
    t = str(col.type).lower()
    if "bool" in t:  # R10：MySQL BOOL=TINYINT(1)，DEFAULT '' 会报 1067 Invalid default value
        return "0"
    if "int" in t or "numeric" in t or "decimal" in t:
        return "0"
    if "datetime" in t or "timestamp" in t:
        return "CURRENT_TIMESTAMP"
    return "''"
