"""测试夹具：SQLite 内存库 + TestClient（06 §5）。"""

import os

# 必须在 import app 前设置，config 读 .env/env
os.environ["DATABASE_URL"] = "sqlite:///./test_crm_geo.db"
os.environ["SECRET_KEY"] = "test-secret-key-please-32bytes-minimum!!"

import pytest
from fastapi.testclient import TestClient
from sqlalchemy import create_engine
from sqlalchemy.orm import sessionmaker
from sqlalchemy.pool import StaticPool

from app.db.base import Base
from app.db.session import get_db
from app.main import create_app
from app.seeds import run_seeds

engine = create_engine(
    "sqlite://",
    connect_args={"check_same_thread": False},
    poolclass=StaticPool,
)
TestingSession = sessionmaker(bind=engine, autoflush=False, expire_on_commit=False)


@pytest.fixture()
def db():
    Base.metadata.create_all(bind=engine)
    session = TestingSession()
    run_seeds(session)
    yield session
    session.close()
    Base.metadata.drop_all(bind=engine)


@pytest.fixture()
def client(db):
    app = create_app()

    def override_get_db():
        yield db

    app.dependency_overrides[get_db] = override_get_db
    with TestClient(app) as c:
        yield c


def make_user(client, username="mgr1", role="manager", name="主管一号", password="pass12345"):
    """登录 admin 建用户，返回 (user_dict, token)。
    R13 权限定稿后 sales 无写权限——默认用 manager 跑业务流程，测销售限制的用例显式传 role="sales"。"""
    admin = client.post("/api/v1/auth/login", json={"username": "admin", "password": "admin123"}).json()
    resp = client.post(
        "/api/v1/users",
        json={"username": username, "password": password, "name": name, "role": role},
        headers={"Authorization": f"Bearer {admin['access_token']}"},
    )
    assert resp.status_code == 200, resp.text
    user = resp.json()
    tokens = client.post("/api/v1/auth/login", json={"username": username, "password": password}).json()
    return user, tokens["access_token"]


def auth_header(token: str) -> dict:
    return {"Authorization": f"Bearer {token}"}
