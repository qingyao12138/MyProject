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
          <h1>把校园规章<br />问成一句人话。</h1>
          <p class="lede">
            提问先在知识库中检索，再交给模型组织回答，并标出原文出处。
          </p>
        </div>

        <p class="stage-meta">知识库可溯源 · 办事流程有路线 · 模型跑在校内</p>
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

/* 底部一行能力概述：不用列表、不用编号，压低到"注脚"的量级 */
.stage-meta {
  margin-top: 34px;
  padding-top: 18px;
  border-top: 1px solid rgba(233, 241, 237, 0.12);
  font-size: 12.5px;
  letter-spacing: 0.04em;
  color: rgba(233, 241, 237, 0.42);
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
  font-size: 12px;
  color: var(--ink-3);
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
  .stage-meta {
    display: none;
  }
  .form-side {
    padding: 34px 24px 40px;
  }
}
</style>
