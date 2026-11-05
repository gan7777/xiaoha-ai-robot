<template>
    <!-- 左边栏 -->
    <div 
        :class="sidebarOpen ? 'translate-x-0' : '-translate-x-full'"
        class="w-64 bg-[#f9fbff] border-r border-gray-200 fixed left-0 top-0 h-full transition-transform duration-300 ease-in-out z-10 overflow-y-auto">
        
        <!-- 侧边栏内容区域 -->
        <div class="p-0 h-full flex flex-col">
            <!-- Logo 与应用名称 -->
            <div class="flex items-center justify-center p-4 cursor-pointer" @click="jumpToIndexPage">
                <SvgIcon name="ai-robot-logo" customCss="w-8 h-8 text-gray-700 mr-3" />
                <span class="text-2xl font-bold font-sans tracking-wide text-gray-800">小哈AI机器人</span>
            </div>

            <!-- 开启新对话按钮 -->
            <button  @click="jumpToIndexPage"
                class="mx-auto mb-[28px] my-2 px-6 py-2 text-white rounded-xl transition-colors new-chat-btn w-fit cursor-pointer">
                <SvgIcon name="new-chat" customCss="w-6 h-6 mr-1.5 inline text-[#4d6bfe]" />
                开启新对话
            </button>


            <!-- 其他工具入口 -->
            <ul class="px-3 text-gray-600 mb-2">
                <li class="flex items-center py-1 px-2 hover:bg-gray-100 rounded-lg cursor-pointer" @click="jumpToCustomerServiceChatPage">
                <SvgIcon name="customer-service" customCss="w-5 h-5 mr-2 inline mb-0" />
                <span>智能客服</span>
                </li>
            </ul>

            <!-- 分割线 -->
            <div class="h-1 border-b border-gray-200 mx-4"></div>

            <!-- 历史对话区域 -->
            <div class="my-4 px-2 overflow-y-auto overflow-x-hidden flex-1" ref="historyChatContainerRef">
                <div class="space-y-1">
                    <div class="text-xs px-3 py-1 text-gray-500 sticky top-0 bg-[#f9fbff] z-10">历史对话</div>

                    <!-- 遍历历史对话列表 -->
                    <div 
                        v-for="(historyChat, index) in historyChats" 
                        :key="index"
                         :class="['relative px-3 py-1 rounded-xl cursor-pointer transition-colors flex items-center justify-between', 
                           selectedChatId === historyChat.uuid ? 'bg-[#e4edfd] text-[#4d6bfe]' : 'hover:bg-[rgb(239,246,255)]']"
                        @click="jumpToChatPage(historyChat.uuid)"
                        @mouseenter="showButton = historyChat.uuid"
                        @mouseleave="showButton = null">
                        
                        <a-tooltip placement="top">
                            <!-- Tooltip 提示文字 -->
                            <template #title>
                              <span>{{ historyChat.summary }}</span>
                            </template>
                        

                            <p class="text-[14px] text-gray-800 overflow-hidden whitespace-nowrap">
                                    {{ historyChat.summary }}
                            </p>
                        </a-tooltip>

                        <!-- 下拉菜单 -->
                        <a-dropdown>
                            <template #overlay>
                                <a-menu @click="handleMenuClick(historyChat.uuid,historyChat.id, historyChat.summary, $event)">
                                    <a-menu-item key="rename">
                                        <EditOutlined />
                                        重命名
                                    </a-menu-item>
                                    <a-menu-item key="delete" danger>
                                        <DeleteOutlined />
                                        删除
                                    </a-menu-item>
                                </a-menu>
                            </template>

                            <!-- 右边菜单按钮 -->
                            <button
                                class="z-10 rounded-lg outline-none justify-center items-center bg-white
                                w-6 h-6 flex absolute right-2 top-1/2 transform -translate-y-1/2 transition-all duration-300 hover:bg-gray-50"
                                :style="{ opacity: showButton === historyChat.uuid ? 1 : 0 }">
                                <EllipsisOutlined class="w-4 h-4 text-gray-500" />
                            </button>
                        </a-dropdown> 
                    </div>
                </div>
            </div>

        </div>
    </div>

    <!-- 侧边栏切换按钮 -->
    <a-tooltip placement="bottom">
        <!-- Tooltip 提示文字 -->
        <template #title>
            <span>{{ sidebarOpen ? '收缩边栏' : '打开边栏' }}</span>
        </template>

        <button 
            :class="sidebarOpen ? 'left-64' : 'left-0'"
            @click="toggleSidebar"
            class="fixed top-4 z-20 bg-white border border-gray-200 rounded-r-lg p-2">
            <!-- 图标 -->
            <SvgIcon 
                :name="sidebarOpen ? 'sidebar-open' : 'sidebar-close'" 
                :customCss="sidebarOpen ? 'w-6 h-6 text-gray-400' : 'w-7 h-7 text-gray-400'" />
        </button>
    </a-tooltip>
    <!-- 删除对话确认框 -->
  <a-modal v-model:open="deleteChatModelOpen" width="400px" :centered=true title="永久删除对话" ok-text="确认" ok-type="danger" cancel-text="取消" 
    @ok="handleDeleteChatModelOk()">
      <p>删除后，该对话将不可恢复。确认删除吗？</p>
  </a-modal>

  <!-- 重命名对话弹出框 -->
<a-modal v-model:open="renameChatModelOpen" width="600px" :centered=true title="重命名对话" ok-text="确认" cancel-text="取消"
@ok="handleRenameChatModelOk()">
		<a-form
                ref="formRef"
                :rules="rules"
                :model="formState"
                :label-col="{ span: 2 }"
                :wrapper-col="{ span: 22 }"
                autocomplete="off"
                >
                    <a-form-item
                      label="摘要"
                      name="summary"
                    >
                      <a-input v-model:value="formState.summary" />
                    </a-form-item>
                </a-form>
</a-modal>

</template>

<script setup>
import SvgIcon from '@/components/SvgIcon.vue'
import { EllipsisOutlined, EditOutlined, DeleteOutlined } from '@ant-design/icons-vue'
import { ref ,reactive,onMounted,onBeforeUnmount,toRaw} from 'vue'
import { useRouter,useRoute } from 'vue-router'
// 导入获取历史对话列表的API
import { findHistoryChatPageList ,deleteChat,renameChat} from '@/api/chat'
import { message } from 'ant-design-vue'



const router = useRouter()

// 历史对话
const historyChats = ref([])

const route = useRoute()

// 当前选中的聊天 ID
const selectedChatId = ref(null)

// 删除对话确认框是否展示
const deleteChatModelOpen = ref(false)
// 被删除的对话 UUID
const deleteChatUUID = ref(null)


// 重命名对话弹出框是否展示
const renameChatModelOpen = ref(false)

// 表单对象
const formState = reactive({
  id: null, // 被重命名对话 ID
  summary: '' // 被重命名对话摘要
})

// 表单引用
const formRef = ref(null)


// 跳转到首页
const jumpToIndexPage = () => {
  router.push('/')
}

// 左边栏滚动区域引用
const historyChatContainerRef = ref(null)

// 定义 props，对外部暴露配置项
const props = defineProps({
    sidebarOpen: { type: Boolean, required: true }, // 左边栏是否展开
})

// 定义 emits
const emit = defineEmits(['toggle-sidebar'])

// 切换侧边栏显示/隐藏
const toggleSidebar = () => {
    emit('toggle-sidebar')
}


// 当前显示右侧栏按钮的聊天 ID
const showButton = ref(null)

onMounted(() => {

   // 🌟 1. 重置初始状态（解决切页面回来数据错乱的问题）
  current.value = 1
  hasMore.value = true
  historyChats.value = []
  isLoadingMore.value = false // 确保加载锁是解锁状态


  // 查询历史对话
  fetchHistoryChats()

  // 检查当前路由是否有 chatId 参数
  const currentChatId = route.params.chatId
  if (currentChatId) {
    // 设置当前选中的对话 ID
    selectedChatId.value = currentChatId
  }

  // 添加滚动监听事件
  if (historyChatContainerRef.value) {
    historyChatContainerRef.value.addEventListener('scroll', handleScroll)
  }

})


onBeforeUnmount(() => {
  // 移除滚动事件监听
  if (historyChatContainerRef.value) {
    historyChatContainerRef.value.removeEventListener('scroll', handleScroll);
  }
})



const handleScroll = () => {
  if (historyChatContainerRef.value) {
    // 获取滚动参数
    const { scrollTop, scrollHeight, clientHeight } = historyChatContainerRef.value;
    // 距离底部的距离
    const scrollPosition = scrollHeight - scrollTop - clientHeight;
    
    // 只有当距离底部小于 50px 时，才触发加载
    if (scrollPosition < 50 && hasMore.value && !isLoadingMore.value) {
      console.log('=== 滚动到底部，触发加载更多历史对话 ===');
      
      // 页码加 1，并请求下一页
      current.value++;
      fetchHistoryChats();
    }
  }
}



// 分页相关状态
// 当前页码（默认第一页）
const current = ref(1)
// 每页展示数据量
const size = ref(20)

// 🌟 新增：是否正在加载、是否还有更多
const isLoadingMore = ref(false)
const hasMore = ref(true) 

// 获取历史对话列表
const fetchHistoryChats = async () => {
  // 如果已经在加载或者没有更多数据了，直接返回
  if (isLoadingMore.value || !hasMore.value) return;
  
  isLoadingMore.value = true;
  
  try {
    const res = await findHistoryChatPageList(current.value, size.value);
    if (res.data.success) {
      const list = res.data.data || [];
      
      if (current.value === 1) {
        // 第一页，直接赋值
        historyChats.value = list;
      } else {
        // 加载更多，拼接到数组末尾（向下滚动加载更多）
        historyChats.value = [...historyChats.value, ...list];
      }
      
      // 更新是否还有更多页
      hasMore.value = res.data.pages > current.value;
    }
  } catch (error) {
    console.error('加载历史对话失败:', error);
    // 如果失败了，把页码回退
    if (current.value > 1) current.value--;
  } finally {
    isLoadingMore.value = false;
  }
}

// 跳转历史对话页
const jumpToChatPage = (chatId) => {
     // 更新被选中的对话 ID
  selectedChatId.value = chatId
  router.push({ name: 'ChatPage', params: { chatId } })
}

// 处理菜单点击
const handleMenuClick = (uuid, id, summary, e) => {
  if (e.key === 'delete') { // 删除对话
    console.log('用户点击了删除对话：', uuid)

    // 🌟 核心补全：保存 UUID，弹出删除确认框
    deleteChatUUID.value = uuid
    deleteChatModelOpen.value = true
  } else if (e.key === 'rename') { // 重命名对话
    console.log('用户点击了重命名对话：', uuid)
    
    // 展示弹出框
    renameChatModelOpen.value = true
    // 保存当前被重命名对话的 ID
    formState.id = id
    // 保存摘要
    formState.summary = summary

    console.log('表单数据：', formState)
  }
}


// 删除对话确认框确认事件
const handleDeleteChatModelOk = () => {
  deleteChat(deleteChatUUID.value).then((res) => {
      if (res.data.success) {
        message.success('删除成功')
		
		// 从 historyChats 数组中删除对应的对话
        const index = historyChats.value.findIndex(chat => chat.uuid === deleteChatUUID.value);
        if (index !== -1) {
          historyChats.value.splice(index, 1);
        }
		
        // 跳转首页
        router.push({ name: 'Index'})
      } else {
        // 提示错误信息
        message.error(res.data.message)
      }
  }).finally(
    // 隐藏确认框
    deleteChatModelOpen.value = false
  )
}

// 校验规则
const rules = {
  summary: [
   { required: true, message: '请输入对话摘要', trigger: 'change' }
  ]
}



// 重命名对话弹出框确认事件
const handleRenameChatModelOk = () => {
  formRef.value
    .validate()
    .then(() => { // 校验通过
      renameChat(formState.id, formState.summary).then(res => {
          if (!res.data.success) {
            // 接口返回失败，提示错误消息
            message.error(res.data.message)

            return
          }

          // 提示操作成功
          message.success('操作成功！')
          
          // 更新 historyChats 数组中对应 id 的对话摘要
          const chatIndex = historyChats.value.findIndex(chat => chat.id === formState.id);
          if (chatIndex !== -1) {
            historyChats.value[chatIndex].summary = formState.summary;
          }
          
          // 关闭弹出框
          renameChatModelOpen.value = false
      })
    })
    .catch(error => { // 校验不通过
      console.log('error', error);
    })
}

// 跳转智能客服聊天页
const jumpToCustomerServiceChatPage = () => {
  router.push({ name: 'CustomerServiceChatPage'})
}

</script>

<style scoped>
.overflow-y-auto {
    scrollbar-color: rgba(0, 0, 0, 0.2) transparent; /* 自定义滚动条颜色 */
}

.new-chat-btn {
    background-color: rgb(219 234 254);
    color: #4d6bfe;
}

.new-chat-btn:hover {
    background-color: #c6dcf8;
}
</style>