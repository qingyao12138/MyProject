/** R13 产品详情弹窗（共享）：订单关联产品点击就地展示，产品库跨页 focus 复用。 */

import { Button, Modal } from "antd";
import { useEffect, useState } from "react";
import { client, errMsg } from "../api/client";
import type { Product } from "../api/types";
import { InfoTable } from "../components/InfoTable";

const PTYPE_LABEL: Record<string, string> = { standard: "标品", service: "服务", custom: "定制" };

export function ProductInfoModal(props: {
  productId: number | null; // 传 id 就地拉详情
  onClose: () => void;
  onEdit?: (p: Product) => void; // 有编辑权限的场景传（产品库）
}) {
  const [product, setProduct] = useState<Product | null>(null);

  useEffect(() => {
    setProduct(null);
    if (props.productId != null) {
      client.get<Product>(`/products/${props.productId}`)
        .then((r) => setProduct(r.data))
        .catch((e) => {
          import("antd").then(({ message }) => message.error(errMsg(e)));
          props.onClose();
        });
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [props.productId]);

  return (
    <Modal
      open={props.productId != null}
      title={`产品详情：${product?.name ?? ""}`}
      footer={props.onEdit && product
        ? [<Button key="edit" type="primary" onClick={() => props.onEdit!(product)}>编辑</Button>]
        : null}
      onCancel={props.onClose}
    >
      {product && (
        <InfoTable rows={[
          ["编号", product.code],
          ["名称", product.name],
          ["类型", PTYPE_LABEL[product.ptype] || product.ptype],
          ["状态", product.status === "on_sale" ? "在售" : "下架"],
          ["售价", `¥${Number(product.sale_price).toLocaleString()}`],
          ["成本", `¥${Number(product.cost_price).toLocaleString()}`],
          ["描述", product.description || "-"],
        ]} />
      )}
    </Modal>
  );
}
