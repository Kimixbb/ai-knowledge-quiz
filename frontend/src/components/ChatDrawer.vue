<template>
  <el-drawer :model-value="modelValue" title="驾轻助手" size="460px"
             @update:model-value="$emit('update:modelValue', $event)">
    <div class="chat-wrap">
      <div class="ctx" v-if="questionTitle">
        <div class="muted">当前题目</div>
        <div class="ctx-text">{{ questionTitle }}</div>
      </div>

      <div ref="bodyRef" class="chat-body">
        <div v-for="(m, i) in messages" :key="i" class="chat-bubble" :class="m.role">
          {{ m.content }}
        </div>
        <div v-if="sending" class="chat-bubble assistant">正在思考…</div>
      </div>

      <div class="quick">
        <el-tag v-for="q in quickQuestions" :key="q" size="small" effect="plain" class="quick-tag" @click="send(q)">
          {{ q }}
        </el-tag>
      </div>

      <div class="input-row">
        <el-input v-model="text" type="textarea" :rows="2" resize="none"
                  placeholder="围绕这道题提问，例如：为什么不是 B？" @keydown.enter.exact.prevent="send()" />
        <el-button type="primary" :loading="sending" @click="send()">发送</el-button>
      </div>
    </div>
  </el-drawer>
</template>

<script setup>
import { nextTick, ref, watch } from 'vue'
import api from '../api'

const props = defineProps({
  modelValue: Boolean,
  questionId: [Number, String],
  questionTitle: String,
  practiceSessionId: [String, Number]
})
defineEmits(['update:modelValue'])

const messages = ref([])
const text = ref('')
const sending = ref(false)
const sessionId = ref(null)
const bodyRef = ref(null)
const quickQuestions = ['为什么不是这个选项？', '有记忆口诀吗？', '这个知识点怎么考？', '再出一道类似的题']

watch(
  () => props.modelValue,
  (v) => {
    if (v && messages.value.length === 0) {
      messages.value.push({
        role: 'assistant',
        content: '你好，我是驾轻。我会结合当前题目的题干、选项、标准答案和你的作答来讲解。你想先弄懂哪一点？'
      })
    }
  }
)

async function scrollBottom() {
  await nextTick()
  if (bodyRef.value) bodyRef.value.scrollTop = bodyRef.value.scrollHeight
}

async function send(preset) {
  const msg = (preset || text.value).trim()
  if (!msg || sending.value) return
  text.value = ''
  messages.value.push({ role: 'user', content: msg })
  sending.value = true
  scrollBottom()
  try {
    const res = await api.post('/ai/chat', {
      sessionId: sessionId.value,
      questionId: props.questionId || null,
      practiceSessionId: props.practiceSessionId || null,
      message: msg
    })
    sessionId.value = res.sessionId
    messages.value.push({ role: 'assistant', content: res.answer })
  } catch (e) {
    messages.value.push({ role: 'assistant', content: '抱歉，助手服务暂时不可用：' + (e.message || '') })
  } finally {
    sending.value = false
    scrollBottom()
  }
}
</script>

<style scoped>
.chat-wrap {
  display: flex;
  flex-direction: column;
  height: calc(100vh - 120px);
}
.ctx {
  background: #f7f9ff;
  border-radius: 8px;
  padding: 10px 12px;
  margin-bottom: 10px;
}
.ctx-text {
  font-size: 13px;
  margin-top: 4px;
  color: #2b3a55;
}
.chat-body {
  flex: 1;
  overflow-y: auto;
  padding-right: 4px;
}
.quick {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  padding: 8px 0;
}
.quick-tag {
  cursor: pointer;
}
.input-row {
  display: flex;
  gap: 8px;
}
</style>
