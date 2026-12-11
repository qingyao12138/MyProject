# 扫描件 OCR 服务镜像：把 tools/ocr_server.py 连同 Python 依赖一起打包
# 目标机不需要装 Python，也不用建 venv
FROM python:3.11-slim

WORKDIR /app

# apt 换国内源：deb.debian.org 在国内拉一次包索引（9MB）能卡十几分钟，
# 实测不换源时整次构建 15 分钟还没过第 3 层。
# Debian 12+ 的源写在 debian.sources 里，只管改域名，路径保持不动。
#
# 装的两个库：
#   libgomp1     onnxruntime 的 OpenMP 运行时，缺了 import 就报 libgomp.so.1
#   libglib2.0-0 opencv 的间接依赖
#
# X11 系列是给 libxcb 用的：rapidocr 的依赖写的是 opencv-python（完整版），
# 不是 headless 版，import cv2 时会按顺序去链接 libxcb.so.1 → libGL.so.1，
# 缺一个就 ImportError。libgl1 约 100MB，是这里最大的一块，但绕不过去——
# 除非卸载完整版 opencv 改装 headless，而两个包都写 cv2/ 目录，卸载会连带删文件。
RUN sed -i 's|deb.debian.org|mirrors.tuna.tsinghua.edu.cn|g; s|security.debian.org|mirrors.tuna.tsinghua.edu.cn|g' /etc/apt/sources.list.d/debian.sources \
    && apt-get update \
    && apt-get install -y --no-install-recommends \
        libgomp1 libglib2.0-0 libgl1 \
        libxcb1 libxext6 libsm6 libxrender1 \
    && rm -rf /var/lib/apt/lists/*

ENV PIP_INDEX_URL=https://pypi.tuna.tsinghua.edu.cn/simple \
    PIP_DISABLE_PIP_VERSION_CHECK=1 \
    PYTHONUNBUFFERED=1

COPY tools/requirements-ocr.txt ./
RUN pip install --no-cache-dir -r requirements-ocr.txt

COPY tools/ocr_server.py ./

# 模型随 rapidocr 包分发，不需要像重排那样从宿主机挂模型目录
ENV OCR_HOST=0.0.0.0 \
    OCR_PORT=8011 \
    OCR_MAX_PAGES=50 \
    OCR_DPI=200

EXPOSE 8011

# 健康检查用 python 自己发请求，免得为 curl 再装一个包
HEALTHCHECK --interval=20s --timeout=5s --start-period=40s --retries=3 \
    CMD python -c "import urllib.request,sys; sys.exit(0 if urllib.request.urlopen('http://127.0.0.1:8011/health', timeout=3).status==200 else 1)"

CMD ["python", "ocr_server.py"]
