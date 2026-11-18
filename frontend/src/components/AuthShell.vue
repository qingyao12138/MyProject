<template>
  <div class="auth">
    <!-- 左侧：版式舞台 -->
    <section class="stage">
      <div class="stage-grid" aria-hidden="true"></div>
      <div class="stage-inner">
        <div class="wordmark">
          <span class="seal">知</span>
          <span class="wordmark-text">校园知问</span>
        </div>

        <div class="stage-copy">
          <p class="stage-eyebrow">RAG · 检索增强生成</p>
          <h1>把校园规章<br />问成一句人话。</h1>
          <p class="lede">
            提问先在知识库中检索，再交给大模型组织回答，并给出原文出处。答案有依据，才敢照着办。
          </p>
        </div>

        <ul class="facts">
          <li>
            <span class="facts-idx">01</span>
            <div>
              <strong>知识库可溯源</strong>
              <span>文档解析、切片、向量化、审核发布，每一步留痕</span>
            </div>
          </li>
          <li>
            <span class="facts-idx">02</span>
            <div>
              <strong>办事流程有路线</strong>
              <span>部门、材料、步骤、联系方式，一次讲清</span>
            </div>
          </li>
          <li>
            <span class="facts-idx">03</span>
            <div>
              <strong>校内本地部署</strong>
              <span>对话与向量模型都跑在本机，资料不出校门</span>
            </div>
          </li>
        </ul>

        <div class="stage-foot">
          <span>高校智能问答与办事导航系统</span>
          <span class="stage-foot-dot"></span>
          <span>v1.0</span>
        </div>
      </div>
    </section>

    <!-- 右侧：表单区 -->
    <section class="form-side">
      <div class="form-inner">
        <slot />
      </div>
      <p class="form-foot">本科毕业设计 · 基于 RAG 技术实现</p>
    </section>
  </div>
</template>

<script setup>
// 登录 / 注册共用的版式外壳：一处维护，两页一致
</script>

<style scoped>
.auth {
  min-height: 100vh;
  min-height: 100dvh;
  display: grid;
  grid-template-columns: 1.15fr 1fr;
  background: var(--paper);
}

/* ---- 左舞台 ---- */
.stage {
  position: relative;
  background: #10231e;
  color: #eaf1ed;
  overflow: hidden;
  display: flex;
}

.stage-grid {
  position: absolute;
  inset: 0;
  background-image:
    linear-gradient(rgba(233, 241, 237, 0.05) 1px, transparent 1px),
    linear-gradient(90deg, rgba(233, 241, 237, 0.05) 1px, transparent 1px);
  background-size: 64px 64px;
  mask-image: radial-gradient(circle at 30% 20%, #000 10%, transparent 78%);
  -webkit-mask-image: radial-gradient(circle at 30% 20%, #000 10%, transparent 78%);
}

.stage::after {
  content: '';
  position: absolute;
  width: 620px;
  height: 620px;
  right: -240px;
  bottom: -280px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(38, 138, 116, 0.45), transparent 62%);
  filter: blur(10px);
  pointer-events: none;
}

.stage-inner {
  position: relative;
  z-index: 1;
  display: flex;
  flex-direction: column;
  padding: 44px 56px 40px;
  width: 100%;
}

.wordmark {
  display: flex;
  align-items: center;
  gap: 10px;
  font-family: var(--font-display);
  letter-spacing: 0.06em;
}

.seal {
  width: 30px;
  height: 30px;
  display: grid;
  place-items: center;
  border-radius: 8px;
  background: #e8f1ed;
  color: #10231e;
  font-family: var(--font-display);
  font-size: 16px;
  font-weight: 700;
}

.wordmark-text {
  font-size: 15px;
}

.stage-copy {
  margin-top: auto;
  padding-top: 48px;
}

.stage-eyebrow {
  font-family: var(--font-mono);
  font-size: 11px;
  letter-spacing: 0.18em;
  text-transform: uppercase;
  color: rgba(233, 241, 237, 0.55);
  margin-bottom: 18px;
}

.stage-copy h1 {
  font-family: var(--font-display);
  font-size: clamp(34px, 3.6vw, 50px);
  line-height: 1.22;
  font-weight: 600;
  letter-spacing: -0.01em;
  color: #f4f8f5;
}

.lede {
  margin-top: 20px;
  max-width: 34ch;
  font-size: 14px;
  line-height: 1.9;
  color: rgba(233, 241, 237, 0.68);
}

.facts {
  list-style: none;
  margin-top: 42px;
  display: grid;
  gap: 2px;
  border-top: 1px solid rgba(233, 241, 237, 0.12);
}

.facts li {
  display: flex;
  gap: 16px;
  padding: 16px 0;
  border-bottom: 1px solid rgba(233, 241, 237, 0.09);
}

.facts-idx {
  font-family: var(--font-mono);
  font-size: 11px;
  color: rgba(233, 241, 237, 0.4);
  padding-top: 3px;
}

.facts strong {
  display: block;
  font-size: 14px;
  font-weight: 600;
  color: #eef4f0;
  letter-spacing: 0.01em;
}

.facts div span {
  display: block;
  margin-top: 3px;
  font-size: 12.5px;
  color: rgba(233, 241, 237, 0.55);
}

.stage-foot {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 30px;
  font-family: var(--font-mono);
  font-size: 11px;
  letter-spacing: 0.08em;
  color: rgba(233, 241, 237, 0.35);
}

.stage-foot-dot {
  width: 3px;
  height: 3px;
  border-radius: 50%;
  background: currentColor;
}

/* ---- 右表单 ---- */
.form-side {
  display: flex;
  flex-direction: column;
  justify-content: center;
  padding: 48px 40px;
  background: var(--paper);
}

.form-inner {
  width: 100%;
  max-width: 348px;
  margin: 0 auto;
}

.form-foot {
  max-width: 348px;
  margin: 36px auto 0;
  font-family: var(--font-mono);
  font-size: 11px;
  letter-spacing: 0.06em;
  color: #a8b0aa;
}

@media (max-width: 960px) {
  .auth {
    grid-template-columns: 1fr;
  }
  .stage {
    min-height: 268px;
  }
  .stage-inner {
    padding: 30px 26px 26px;
  }
  .stage-copy {
    padding-top: 28px;
    margin-top: 0;
  }
  .stage-copy h1 {
    font-size: 30px;
  }
  .lede {
    margin-top: 14px;
    font-size: 13px;
    line-height: 1.75;
  }
  .facts,
  .stage-foot {
    display: none;
  }
  .form-side {
    padding: 34px 24px 40px;
  }
}
</style>
