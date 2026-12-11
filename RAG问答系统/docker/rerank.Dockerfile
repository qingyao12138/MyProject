# 重排服务镜像：把 tools/rerank_server.py 连同 Python 依赖一起打包
# 目标机不需要装 Python，也不用建 venv
FROM python:3.11-slim

WORKDIR /app

# onnxruntime 依赖 OpenMP 运行时，slim 镜像里没有，缺了会在 import 时报 libgomp.so.1 找不到
RUN apt-get update \
    && apt-get install -y --no-install-recommends libgomp1 \
    && rm -rf /var/lib/apt/lists/*

ENV PIP_INDEX_URL=https://pypi.tuna.tsinghua.edu.cn/simple \
    PIP_DISABLE_PIP_VERSION_CHECK=1 \
    PYTHONUNBUFFERED=1

COPY tools/requirements-rerank.txt ./
RUN pip install --no-cache-dir -r requirements-rerank.txt

COPY tools/rerank_server.py ./

# 模型不打进镜像（279MB，且换模型不该重建镜像），由 compose 从宿主机挂进来
ENV RERANK_MODEL_DIR=/models/bge-reranker-base \
    RERANK_HOST=0.0.0.0 \
    RERANK_PORT=8010

EXPOSE 8010

# 健康检查用 python 自己发请求，免得为 curl 再装一个包
HEALTHCHECK --interval=20s --timeout=5s --start-period=40s --retries=3 \
    CMD python -c "import urllib.request,sys; sys.exit(0 if urllib.request.urlopen('http://127.0.0.1:8010/health', timeout=3).status==200 else 1)"

CMD ["python", "rerank_server.py"]
