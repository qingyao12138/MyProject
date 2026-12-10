"""临时补丁脚本：给各 service 加审计写入（黑盒 BUG-14）。"""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1] / "backend"

# ---- auth_service ----
p = ROOT / "app/services/auth_service.py"
t = p.read_text(encoding="utf-8")
t = t.replace(
    "    db.add(user)\n    db.commit()\n    db.refresh(user)\n    return user",
    "    db.add(user)\n    db.flush()\n"
    "    from app.services.audit import write_audit\n\n"
    '    write_audit(db, table_name="sys_users", record_id=user.id, action="create",\n'
    '                operator_id=operator.id, changed={"username": {"old": None, "new": user.username}})\n'
    "    db.commit()\n    db.refresh(user)\n    return user",
)
t = t.replace(
    "    if data.name is not None:\n        user.name = data.name",
    "    old_name, old_role, old_active = user.name, user.role, user.is_active\n"
    "    if data.name is not None:\n        user.name = data.name",
)
t = t.replace(
    '    if data.password is not None:\n        user.password_hash = hash_password(data.password)\n    db.commit()\n    db.refresh(user)\n    return user',
    '    changed = {}\n'
    "    if data.password is not None:\n        user.password_hash = hash_password(data.password)\n"
    '        changed["password"] = {"old": "***", "new": "***"}\n'
    "    from app.services.audit import diff_fields, write_audit\n\n"
    "    audit_diff = diff_fields(\n"
    '        {"name": old_name, "role": old_role, "is_active": old_active},\n'
    '        {"name": user.name, "role": user.role, "is_active": user.is_active},\n'
    "    )\n"
    "    audit_diff.update(changed)\n"
    "    if audit_diff:\n"
    '        write_audit(db, table_name="sys_users", record_id=user.id, action="update",\n'
    "                    operator_id=operator.id, changed=audit_diff)\n"
    "    db.commit()\n    db.refresh(user)\n    return user",
)
p.write_text(t, encoding="utf-8")
print("auth_service audit ok")

# ---- customer_service ----
p = ROOT / "app/services/customer_service.py"
t = p.read_text(encoding="utf-8")
t = t.replace(
    "    db.add(customer)\n    db.commit()\n    db.refresh(customer)\n    return customer, warning",
    "    db.add(customer)\n    db.flush()\n"
    "    from app.services.audit import write_audit\n\n"
    '    write_audit(db, table_name="crm_customers", record_id=customer.id, action="create",\n'
    '                operator_id=user.id, changed={"name": {"old": None, "new": customer.name}})\n'
    "    db.commit()\n    db.refresh(customer)\n    return customer, warning",
)
t = t.replace(
    "    for k, v in payload.items():\n        setattr(customer, k, v)\n    db.commit()\n    db.refresh(customer)\n    return customer\n\n\ndef customer_360",
    "    old = {k: getattr(customer, k) for k in payload}\n"
    "    for k, v in payload.items():\n        setattr(customer, k, v)\n"
    "    from app.services.audit import diff_fields, write_audit\n\n"
    "    changed = diff_fields(old, payload)\n"
    "    if changed:\n"
    '        write_audit(db, table_name="crm_customers", record_id=customer.id, action="update",\n'
    "                    operator_id=user.id, changed=changed)\n"
    "    db.commit()\n    db.refresh(customer)\n    return customer\n\n\ndef customer_360",
)
p.write_text(t, encoding="utf-8")
print("customer_service audit ok")

# ---- opportunity_service ----
p = ROOT / "app/services/opportunity_service.py"
t = p.read_text(encoding="utf-8")
t = t.replace(
    '    opp.status = "won"\n    opp.won_at = datetime.now()\n    db.commit()',
    '    opp.status = "won"\n    opp.won_at = datetime.now()\n'
    "    from app.services.audit import write_audit\n\n"
    '    write_audit(db, table_name="crm_opportunities", record_id=opp.id, action="state_change",\n'
    '                operator_id=user.id, changed={"status": {"old": "open", "new": "won"}})\n'
    "    db.commit()",
)
t = t.replace(
    '    opp.status = "lost"\n    opp.lost_reason = data.lost_reason\n    db.commit()',
    '    opp.status = "lost"\n    opp.lost_reason = data.lost_reason\n'
    "    from app.services.audit import write_audit\n\n"
    '    write_audit(db, table_name="crm_opportunities", record_id=opp.id, action="state_change",\n'
    "                operator_id=user.id,\n"
    '                changed={"status": {"old": "open", "new": "lost"}, "lost_reason": {"old": None, "new": data.lost_reason}})\n'
    "    db.commit()",
)
p.write_text(t, encoding="utf-8")
print("opportunity_service audit ok")

# ---- lead_service ----
p = ROOT / "app/services/lead_service.py"
t = p.read_text(encoding="utf-8")
t = t.replace(
    "    db.add(lead)\n    db.commit()\n    db.refresh(lead)\n    return lead",
    "    db.add(lead)\n    db.flush()\n"
    "    from app.services.audit import write_audit\n\n"
    '    write_audit(db, table_name="crm_leads", record_id=lead.id, action="create",\n'
    '                operator_id=user.id, changed={"name": {"old": None, "new": lead.name}})\n'
    "    db.commit()\n    db.refresh(lead)\n    return lead",
)
t = t.replace(
    '    if lead.status in ("converted", "invalid"):\n        raise StateConflictError("线索已是终态")\n    lead.status = "invalid"',
    '    if lead.status in ("converted", "invalid"):\n        raise StateConflictError("线索已是终态")\n'
    "    old_status = lead.status\n    lead.status = \"invalid\"",
)
t = t.replace(
    '    lead.remark = (lead.remark or "") + f"\\n[无效原因] {data.reason}"\n    db.commit()',
    '    lead.remark = (lead.remark or "") + f"\\n[无效原因] {data.reason}"\n'
    "    from app.services.audit import write_audit\n\n"
    '    write_audit(db, table_name="crm_leads", record_id=lead.id, action="state_change",\n'
    '                operator_id=user.id, changed={"status": {"old": old_status, "new": "invalid"}})\n'
    "    db.commit()",
)
p.write_text(t, encoding="utf-8")
print("lead_service audit ok")

# ---- product_service ----
p = ROOT / "app/services/product_service.py"
t = p.read_text(encoding="utf-8")
t = t.replace(
    "    db.add(product)\n    db.commit()\n    db.refresh(product)\n    return product",
    "    db.add(product)\n    db.flush()\n"
    "    from app.services.audit import write_audit\n\n"
    '    write_audit(db, table_name="crm_products", record_id=product.id, action="create",\n'
    '                operator_id=user.id, changed={"code": {"old": None, "new": product.code}})\n'
    "    db.commit()\n    db.refresh(product)\n    return product",
)
t = t.replace(
    "    for k, v in payload.items():\n        setattr(product, k, v)\n    db.commit()\n    db.refresh(product)\n    return product",
    "    old = {k: getattr(product, k) for k in payload}\n"
    "    for k, v in payload.items():\n        setattr(product, k, v)\n"
    "    from app.services.audit import diff_fields, write_audit\n\n"
    "    changed = diff_fields(old, payload)\n"
    "    if changed:\n"
    '        write_audit(db, table_name="crm_products", record_id=product.id, action="update",\n'
    "                    operator_id=user.id, changed=changed)\n"
    "    db.commit()\n    db.refresh(product)\n    return product",
)
p.write_text(t, encoding="utf-8")
print("product_service audit ok")

# ---- dict_service ----
p = ROOT / "app/services/dict_service.py"
t = p.read_text(encoding="utf-8")
t = t.replace(
    "    db.add(opt)\n    db.commit()\n    db.refresh(opt)\n    return opt",
    "    db.add(opt)\n    db.flush()\n"
    "    from app.services.audit import write_audit\n\n"
    '    write_audit(db, table_name="sys_dict_options", record_id=opt.id, action="create",\n'
    "                operator_id=operator.id,\n"
    '                changed={"value": {"old": None, "new": f"{opt.dict_type}:{opt.value}"}})\n'
    "    db.commit()\n    db.refresh(opt)\n    return opt",
)
t = t.replace(
    "    for k, v in data.model_dump(exclude_unset=True).items():\n        setattr(opt, k, v)\n    db.commit()\n    db.refresh(opt)\n    return opt",
    "    payload = data.model_dump(exclude_unset=True)\n"
    "    old = {k: getattr(opt, k) for k in payload}\n"
    "    for k, v in payload.items():\n        setattr(opt, k, v)\n"
    "    from app.services.audit import diff_fields, write_audit\n\n"
    "    changed = diff_fields(old, payload)\n"
    "    if changed:\n"
    '        write_audit(db, table_name="sys_dict_options", record_id=opt.id, action="update",\n'
    "                    operator_id=operator.id, changed=changed)\n"
    "    db.commit()\n    db.refresh(opt)\n    return opt",
)
p.write_text(t, encoding="utf-8")
print("dict_service audit ok")
