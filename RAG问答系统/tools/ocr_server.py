"""扫描件 OCR 服务：PDF / 图片 -> 纯文本。

为什么需要它：Tika 只能抽「文字层」。红头文件、盖章通知、拍照传上来的表格这类
扫描件本身没有文字层，Tika 抽出来是空的或者只有页眉页码（实测《本科生学籍管理规定》
整篇只剩 56 字），但它同样不会报错——于是文档「上传成功」却等于没入库，
而且不报错，事后极难发现。

这个服务由 Java 侧在上传链路里按需调用：先让 Tika 抽一遍，抽出来的正文过短
且文件是 PDF 时，把原始字节转过来做 OCR，拿回文本来替代。

模型：RapidOCR（PaddleOCR 检测/识别模型的 ONNX 版），onnxruntime CPU 推理，
模型随包分发，不额外下载。中文公文实测 200DPI 单页 0.4~1 秒。

接口：
    POST /ocr            请求体是文件原始字节（PDF 或 PNG/JPG）
    -> {"kind": "pdf", "pages": [{"page": 1, "text": "..."}], "chars": 1234, "cost_ms": 800}

    GET /health
    -> {"status": "ok", "engine": "rapidocr", "max_pages": 50, "dpi": 200}
"""
import io
import os
import time

import numpy as np
import pypdfium2 as pdfium
import uvicorn
from fastapi import FastAPI, Request
from fastapi.responses import JSONResponse
from PIL import Image
from rapidocr_onnxruntime import RapidOCR

# 单次请求最多处理多少页。超过就截断——一份 200 页的扫描件能跑十分钟，
# 而上传接口是同步的，不能让它把连接挂死。
MAX_PAGES = int(os.environ.get("OCR_MAX_PAGES", "50"))
# 渲染 DPI。150 时小号仿宋开始丢笔画，300 耗时翻倍而准确率没明显提升，取 200。
DPI = int(os.environ.get("OCR_DPI", "200"))
# 置信度下限。低于它的识别结果多半是印章、水印、装订线造成的幻觉，
# 留着反而污染关键词倒排表。
MIN_CONF = float(os.environ.get("OCR_MIN_CONF", "0.5"))

engine = RapidOCR()
print("OCR 引擎已加载：rapidocr(onxxruntime)，最大页数 %d，DPI %d，置信度下限 %.2f"
      % (MAX_PAGES, DPI, MIN_CONF))

app = FastAPI(title="campus-ocr")


def ocr_image(image: Image.Image) -> str:
    """识别单张图片，返回按行拼接的文本。"""
    if image.mode not in ("RGB", "L"):
        image = image.convert("RGB")
    result, _ = engine(np.array(image))
    if not result:
        return ""
    # result 每项是 [四点坐标, 文本, 置信度]，引擎已按阅读顺序排列
    return "\n".join(text for _, text, score in result if score >= MIN_CONF)


def ocr_pdf(data: bytes):
    pdf = pdfium.PdfDocument(data)
    total = len(pdf)
    count = min(total, MAX_PAGES)
    pages = []
    for index in range(count):
        bitmap = pdf[index].render(scale=DPI / 72)
        image = bitmap.to_pil()
        pages.append({"page": index + 1, "text": ocr_image(image)})
    pdf.close()
    return pages, total


@app.post("/ocr")
async def ocr(request: Request):
    start = time.perf_counter()
    data = await request.body()
    if not data:
        return JSONResponse({"error": "请求体为空"}, status_code=400)

    try:
        if data[:5] == b"%PDF-":
            pages, total = ocr_pdf(data)
            # 页码之间留空行：切块时按段落边界断句，紧贴着会把上页尾句和下页首句并成一句
            text = "\n\n".join(page["text"] for page in pages)
            return {
                "kind": "pdf",
                "pages": pages,
                "page_count": total,
                "truncated": total > len(pages),
                "chars": len(text),
                "cost_ms": round((time.perf_counter() - start) * 1000),
            }

        image = Image.open(io.BytesIO(data))
        text = ocr_image(image)
        return {
            "kind": "image",
            "pages": [{"page": 1, "text": text}],
            "page_count": 1,
            "truncated": False,
            "chars": len(text),
            "cost_ms": round((time.perf_counter() - start) * 1000),
        }
    except Exception as error:  # 引擎或文件损坏，回 400 让 Java 侧降级而不是重试
        return JSONResponse({"error": "%s: %s" % (type(error).__name__, error)}, status_code=400)


@app.get("/health")
def health():
    return {"status": "ok", "engine": "rapidocr", "max_pages": MAX_PAGES, "dpi": DPI}


if __name__ == "__main__":
    port = int(os.environ.get("OCR_PORT", "8011"))
    # 同重排服务：本机自举只需要回环，容器里必须显式设为 0.0.0.0
    host = os.environ.get("OCR_HOST", "127.0.0.1")
    uvicorn.run(app, host=host, port=port, log_level="warning")
