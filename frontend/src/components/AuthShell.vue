<template>
  <div class="auth">
    <!-- 底：极淡网格 + 中心光晕，只做氛围 -->
    <div class="backdrop" aria-hidden="true"></div>

    <div class="wordmark">
      <span class="seal">知</span>
      <span class="wordmark-text">校园知问</span>
    </div>

    <main class="content">
      <slot />
    </main>
  </div>
</template>

<script setup>
// 登录 / 注册共用：极简居中，白底细网格 + 淡光晕，表单是唯一焦点
</script>

<style scoped>
.auth {
  position: relative;
  min-height: 100vh;
  min-height: 100dvh;
  display: grid;
  place-items: center;
  padding: 40px 20px;
  background: #fbfbfa;
  overflow: hidden;
}

.backdrop {
  position: absolute;
  inset: 0;
  pointer-events: none;
}

/* 细网格：中心清楚、四周淡出 */
.backdrop::before {
  content: '';
  position: absolute;
  inset: 0;
  background-image:
    linear-gradient(rgba(23, 32, 29, 0.045) 1px, transparent 1px),
    linear-gradient(90deg, rgba(23, 32, 29, 0.045) 1px, transparent 1px);
  background-size: 72px 72px;
  -webkit-mask-image: radial-gradient(60% 55% at 50% 45%, #000 0%, transparent 80%);
  mask-image: radial-gradient(60% 55% at 50% 45%, #000 0%, transparent 80%);
}

/* 中心一层极淡主色光晕，避免白得发空 */
.backdrop::after {
  content: '';
  position: absolute;
  width: 760px;
  height: 760px;
  left: 50%;
  top: 46%;
  transform: translate(-50%, -50%);
  border-radius: 50%;
  background: radial-gradient(circle, rgba(26, 107, 92, 0.11), transparent 62%);
}

.wordmark {
  position: absolute;
  top: 40px;
  left: 48px;
  display: flex;
  align-items: center;
  gap: 10px;
}

.seal {
  width: 30px;
  height: 30px;
  display: grid;
  place-items: center;
  border-radius: var(--r-sm);
  background: var(--brand-deep);
  color: #eaf3ef;
  font-family: var(--font-display);
  font-size: 16px;
  font-weight: 500;
}

.wordmark-text {
  font-family: var(--font-display);
  font-size: 15px;
  font-weight: 500;
  color: var(--ink);
}

.content {
  position: relative;
  z-index: 1;
  width: 100%;
  max-width: 340px;
}

@media (max-width: 680px) {
  .auth {
    place-items: start center;
    padding: 28px 20px 40px;
    overflow-y: auto;
  }

  .wordmark {
    position: static;
    justify-self: start;
    margin-bottom: 56px;
  }

  .content {
    max-width: 100%;
  }
}
</style>
