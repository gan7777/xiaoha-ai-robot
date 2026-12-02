<template>
    <Layout>
        <!-- 主内容区域 -->
        <template #main-content>
            <div class="h-screen flex flex-col overflow-y-auto" ref="chatContainer">
                <!-- 聊天记录区域 -->
                <div class="flex-1 max-w-3xl mx-auto pb-24 pt-4 px-4 w-full">
                    <!-- 遍历聊天记录 -->
                    <template v-for="(chat, index) in chatList" :key="index">
                    <!-- 用户提问消息（靠右） -->
                    <div v-if="chat.role === 'user'" class="flex justify-end mb-4">
                        <div class="quesiton-container">
                        <p>{{ chat.content }}</p>
                        </div>
                    </div>

                    <!-- 大模型回复消息（靠左） -->
                    <div v-else class="flex mb-4">
                        <!-- 头像 -->
                        <div class="flex-shrink-0 mr-3">
                        <div class="w-8 h-8 rounded-full flex items-center justify-center border border-gray-200">
                            <SvgIcon name="deepseek-logo" customCss="w-5 h-5"></SvgIcon>
                        </div>
                        </div>
                        <!-- 回复的内容 -->
                        <div class="p-1 mb-2 max-w-[90%]">
                            <LoadingDots v-if="chat.loading" />

                             <!-- 推理过程展示 -->
                            <div v-if="chat.reasoning" class=" text-gray-500 mb-5">
                            <div class="mb-1">深度思考</div>
                            <StreamMarkdownRender customCss="px-2 border-l-2 border-gray-200 text-gray-500!" :content="chat.reasoning" />
                            </div>

                            <!-- 正式回答 -->
                            <StreamMarkdownRender :content="chat.content" />

                            <!-- 中断提示：status=0 表示后台已把未生成完整的回答落库，内容可能不完整 -->
                            <div v-if="chat.status === 0" class="mt-2 text-xs text-amber-600!">
                                ⚠️ 该回答未生成完整（流式过程中断），内容可能不完整。
                            </div>


                        </div>
                    </div>
                    </template>
                </div>





                <!-- 提问输入框 -->
                <ChatInputBox
                 v-model="message"
                 containerClass="sticky max-w-3xl mx-auto bg-white bottom-8 left-0 w-full"
                 @sendMessage="sendMessage"
                />
            </div>
        </template>
    </Layout>
</template>

<script setup>
import { ref, onBeforeUnmount, nextTick, onMounted ,watch} from 'vue'
import SvgIcon from '@/components/SvgIcon.vue'
import StreamMarkdownRender from '@/components/StreamMarkdownRender.vue'
import { fetchEventSource } from '@microsoft/fetch-event-source'
import Layout from '@/layouts/Layout.vue'
import { findChatMessagePageList } from '@/api/chat'
import LoadingDots from '@/components/LoadingDots.vue'
import { useRoute } from 'vue-router' // 🌟 新增

const route = useRoute() // 🌟 新增
const chatId = ref(route.params.chatId || '') // 🌟 从路由参数中获取 chatId

// 聊天容器引用
const chatContainer = ref(null)


// 导入Pinia store
import { useChatStore } from '@/stores/chatStore'

// 获取 chat store
const chatStore = useChatStore()


// 分页相关状态
// 当前页码（默认第一页）
const current = ref(1)
// 每页展示数据量
const size = ref(20)

// 🌟 1. 在这里声明 controller 变量
let controller = null 

// 聊天记录
const chatList = ref([])

// 输入框内容
const message = ref('')
// textarea 引用
const textareaRef = ref(null)

// SSE 连接对象
const eventSource = ref(null)

// 自动调整 textarea 高度
const autoResize = () => {
  const textarea = textareaRef.value;
  if (textarea) {
    textarea.style.height = 'auto'
    const newHeight = Math.min(textarea.scrollHeight, 300);
    textarea.style.height = newHeight + 'px';
    textarea.style.overflowY = textarea.scrollHeight > 300 ? 'auto' : 'hidden';
  }
}

// 滚动到最新消息
const scrollToBottom = () => {
  // 🌟 直接使用 chatContainer.value
  if (chatContainer.value) {
    chatContainer.value.scrollTop = chatContainer.value.scrollHeight
  }
}

// 联网检索中的占位提示（后端下发 status=searching 状态帧时显示，正文到达后会被覆盖）
const SEARCHING_TIP = '正在联网检索并读取网页正文，请稍候…'

// 发送消息
const sendMessage = async (payload) => {
  if (!message.value.trim()) return

  const userMessage = message.value.trim()
  // 添加用户消息
  chatList.value.push({ role: 'user', content: userMessage ,loading:true})
  message.value = ''
  
  if (textareaRef.value) {
    textareaRef.value.style.height = 'auto'
  }

  // 占位消息（助手回复）
  chatList.value.push({ role: 'assistant', content: '',reasoning: '', loading: true })
  await nextTick()
  scrollToBottom()

  // 🌟 构建 POST 请求体
  const requestBody = {
    message: userMessage,
    chatId: chatId.value,
    // 优先取子组件传来的 payload，如果没有则取全局 store 里的状态
    modelName: payload?.selectedModel?.name || chatStore.selectedModel?.name,
    networkSearch: payload?.isNetworkSearch ?? chatStore.isNetworkSearchSelected
  }

  let responseText = ''
  let reasoningText = ''


  try {
    controller = new AbortController() // 创建中断控制器
    
    // 🌟 使用 fetchEventSource (注意这里走 Vite 代理 /api)
    fetchEventSource('/api/chat/completion', {
      method: 'POST',
      signal: controller.signal,
      headers: {
        'Content-Type': 'application/json',
        // Token 鉴权：与后端 xiaoha.auth.token / XIAOHA_AUTH_TOKEN 一致；
        // 后端未配置 token 时放行，此处留空不影响本地开发
        'X-Auth-Token': import.meta.env.VITE_AUTH_TOKEN || '',
      },
      body: JSON.stringify(requestBody),
      onmessage(msg) {
  if (msg.event === '') {
    try {
    let parseJson = JSON.parse(msg.data)
    
    // 🌟 处理状态帧（后端在联网搜索前下发，用于保持连接不断流）
    // 只做占位提示，不参与正文累加，真实回答到达时会被整段覆盖
    if (parseJson.status === 'searching') {
      const idx = chatList.value.length - 1
      if (idx >= 0) {
        const assistMsg = chatList.value[idx]
        assistMsg.loading = false
        assistMsg.content = SEARCHING_TIP
      }
      scrollToBottom()
      return
    }

    const lastIndex = chatList.value.length - 1
    if (lastIndex >= 0) {
      const lastMessage = chatList.value[lastIndex]
      if (lastMessage.loading) {
        lastMessage.loading = false;
      }

      // 🌟 处理推理过程（过滤 null 字符串）
      if (parseJson.reasoning && parseJson.reasoning !== 'null') {
        reasoningText += parseJson.reasoning
        lastMessage.reasoning = reasoningText
      }
      
      // 🌟 处理正常回复（过滤 null 字符串）
      if (parseJson.v && parseJson.v !== 'null') {
        responseText += parseJson.v
        lastMessage.content = responseText
      }
    }
      scrollToBottom()
    } catch (e) {
      console.error('JSON解析失败', e, msg.data)
    }
  } 
        // 后端发送关闭事件
        else if (msg.event === 'close') {
          console.log('-- SSE 正常关闭')
          closeSSE()
        }
      },
      onerror(err) {
        console.error('SSE 发生错误:', err)

        // ===== 情况一：HTTP 层错误（业务异常、鉴权失效等）=====
        // 这类错误必须 throw，否则 fetch-event-source 会自动重连，
        // 等于把同一个请求重发一遍，重复调用大模型、重复消耗 token
        if (err.response) {
          console.log('后端 HTTP 状态码:', err.response.status)
          err.response.text().then(text => {
            console.error('后端真实报错内容:', text)
          })
          throw err
        }

        // ===== 情况二：连接层错误（切后台、网络抖动导致连接被中断）=====
        // 没有 response 对象，说明请求没拿到 HTTP 响应。此时不再重发请求（避免重复调用大模型），
        // 但要保留页面上已经渲染出来的那部分内容，而不是直接覆盖成一句报错
        const lastIdx = chatList.value.length - 1
        if (lastIdx >= 0) {
          const assistMsg = chatList.value[lastIdx]
          assistMsg.loading = false
          if (!assistMsg.content || assistMsg.content === SEARCHING_TIP) {
            assistMsg.content = '网络连接中断，回答未完成，请重试。'
          } else {
            assistMsg.content = assistMsg.content + '\n\n> ⚠️ 网络连接中断，后续内容可能不完整。'
          }
        }

        throw err // 仍然抛出，阻止 fetchEventSource 自动重试
      },
      onclose() {
        console.log('-- SSE 连接关闭')
        closeSSE()
      }
    })
  } catch (error) {
    console.error('发送消息异常:', error)
    const lastIndex = chatList.value.length - 1
    if (chatList.value[lastIndex].content === '') {
      chatList.value[lastIndex].content = '抱歉，请求出错了，请稍后重试。'
    }
  }
}

// 关闭 SSE 连接
const closeSSE = () => {
  if (eventSource.value) {
    eventSource.value.close()
    eventSource.value = null
  }
}

// 组件挂载时，接收首页传来的第一条消息并自动发送
onMounted(() => {

    // 加载历史消息
  loadHistoryMessages()

  // 为聊天容器添加滚动事件监听器
  if (chatContainer.value) {
    // 添加监听事件
    chatContainer.value.addEventListener('scroll', handleScroll);
  }

  // 🌟 1. 统一变量名，定义为 firstMessage
  const firstMessage = history.state?.firstMessage
  
  // 2. 检查跳转路由时，是否有初始消息
  if (firstMessage) {
    message.value = firstMessage
    
    // 发送消息
    sendMessage({
      selectedModel: chatStore.selectedModel,
      isNetworkSearch: chatStore.isNetworkSearchSelected
    })
    
    // 3. 发送消息后清除 history.state 中的 firstMessage，防止刷新页面时重复发送
    if (history.replaceState) {
      const newState = { ...history.state }
      delete newState.firstMessage
      history.replaceState(newState, document.title)
    }
  }
})


// 是否正在加载中 (解决并发请求后续页数据问题)
const isLoadingMore = ref(false)

// 是否还有下一页数据（默认有）
const hasMore = ref(true)

// 加载历史对话消息
const loadHistoryMessages = async () => {

    if (!chatId.value) return;

    // 无论成功失败，请求完成后都需要重置加载状态
      isLoadingMore.value = false

  findChatMessagePageList(current.value, size.value, chatId.value).then((res) => {
      console.log('历史记录接口返回的数据:', res.data) // 加这一行
    if (res.data.success && res.data.data) {
        const historyMessages = res.data.data
        hasMore.value = res.data.pages > current.value
        // 将历史消息添加到聊天列表顶部
        chatList.value = [...historyMessages, ...chatList.value];
        // 滚动到底部
        nextTick(() => scrollToBottom())
      }
  }).catch(err => console.error('加载历史记录失败:', err))
}


// 组件卸载前关闭连接
onBeforeUnmount(() => {
  closeSSE()

  // 移除滚动事件监听
  if (chatContainer.value) {
    chatContainer.value.removeEventListener('scroll', handleScroll);
  }
})


// 监听滚动事件
const handleScroll = () => {
  if (chatContainer.value) {
    // 到滚动区域顶部的距离
    const scrollTop = chatContainer.value.scrollTop
    // 滚动区域完整高度
    const scrollHeight = chatContainer.value.scrollHeight
    
    // 打印滚动过程中的详细日志
    console.log('=== 滚动事件日志 ===')
    console.log('scrollTop:', scrollTop)
    console.log('scrollHeight:', scrollHeight)
    console.log('isLoadingMore:', isLoadingMore.value)
    console.log('hasMore:', hasMore.value)

     // 当用户向上滚动到顶部附近时，加载更多历史消息
    if (scrollTop < 50&& hasMore.value) {
      console.log('=== 触发加载更多历史消息 ===');
      loadMoreHistoryMessages();
    }
  }
}

// 监听路由参数变化
watch(() => route.params.chatId, (newChatId) => {
  if (newChatId) {
    // 更新对话 ID
    chatId.value = newChatId
    // 清空历史消息
    chatList.value = []
    // 设置页码为第一页
    current.value = 1
    // 加载历史消息
    loadHistoryMessages()
  }
})


// 加载更多历史消息
const loadMoreHistoryMessages = async () => {
  console.log('=== 开始加载更多历史消息 ===')
  console.log('当前页码:', current.value)
  
 // 双重检查：
  // 1. 如果当前页面已经是最后一页，则不再发送请求
  // 2. 如果已经有请求在进行中，则不再发送请求
  if (!hasMore.value) {
    console.log('=== 没有更多历史消息，不再请求 ===')
    return
  }
  
  if (isLoadingMore.value) {
    console.log('=== 已有加载请求正在进行中，不再发送新请求 ===')
    return
  }


  // 计算下一页页码（向上滑动加载更早的历史消息，页码应该增加）
  const nextPageNo = current.value + 1
  console.log('=== 计算下一页页码 ===', nextPageNo)
  
  // 保存当前页码用于错误恢复
  const currentTemp = current.value
  // 当前需要请求的页码
  current.value = nextPageNo
  
  try {
    await loadHistoryMessages();
  } catch (error) {
    // 恢复页码
    current.value = currentTemp;
  }
}

</script>

<style scoped>
.quesiton-container {
  font-size: 16px;
  line-height: 28px;
  color: #262626;
  padding: calc((44px - 28px) / 2) 20px;
  box-sizing: border-box;
  white-space: pre-wrap;
  word-break: break-word;
  background-color: #eff6ff;
  border-radius: 14px;
  max-width: calc(100% - 48px);
  position: relative;
}

/* 聊天内容区域样式 */
.overflow-y-auto {
  scrollbar-color: rgba(0, 0, 0, 0.2) transparent; /* 自定义滚动条颜色 */
}
</style>