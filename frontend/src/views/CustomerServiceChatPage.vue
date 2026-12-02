<template>
    <!-- 主内容区域 -->
    <div class="h-screen flex flex-col overflow-y-auto" ref="chatContainer">
        
        <a-tooltip placement="right">
          <!-- Tooltip 提示文字 -->
          <template #title>
            <span>返回首页</span>
          </template>
          <!-- 返回首页按钮 -->
          <div class="fixed top-4 left-4 z-10">
            <button class="w-10 h-10 rounded-full bg-white border border-gray-200 flex items-center justify-center cursor-pointer 
            shadow-xs hover:bg-gray-100 transition-all duration-200" @click="jumpHomePage">
                <SvgIcon name="back" customCss="w-5 h-5 text-gray-500"></SvgIcon>
            </button>
          </div>
        </a-tooltip>


         <!-- 抽屉 -->
      <a-drawer width="80%" title="客服问答物料管理" placement="right" :open="settingsDrawerOpen" @close="onSettingsDrawerClose">
        <!-- 搜索区域 -->
          <div class="mb-5">
            <a-form
              layout="inline"
              :model="formState"
            >
              <a-form-item label="文件名称：" name="fileName">
                <a-input v-model:value="formState.fileName" placeholder="请输入文件名称（模糊查询）" style="width: 230px" allowClear>
                </a-input>
              </a-form-item>
              <a-form-item label="创建时间：" name="startEndDate">
                <a-range-picker v-model:value="formState.startEndDate" />
              </a-form-item>
              <a-button type="primary" :icon="h(SearchOutlined)" class="mr-3" @click="handleSearch">查询</a-button>
              <a-button :icon="h(RedoOutlined)" @click="handleReset">重置</a-button>
            </a-form>
            <!-- 分割线 -->
            <a-divider />
          </div>
        
        <a-button type="primary" class="mb-5" :icon="h(UploadOutlined)" @click="triggerFileUpload" :loading="uploadBtnLoading">上传 Markdown 文件</a-button>
        <!-- 隐藏的 file input 元素 -->
          <input 
            type="file" 
            ref="fileInput" 
            @change="handleFileSelect" 
            class="hidden"
            accept=".md,.markdown,text/markdown,.mp4,.mov,.avi"
          />
        <a-table :dataSource="dataSource" :columns="columns" :pagination="pagination" @change="handleTableChange" :loading="loading">
            <template #bodyCell="{ column, record }">
              <template v-if="column.key === 'action'">
                <span>
                  <a-button @click="showEditMarkdownModel(record)">编辑</a-button>
                  <a-divider type="vertical" />
                  <a-button danger @click="showDeleteMarkdownModel(record.id)">删除</a-button>
                </span>
              </template>
              <template v-else-if="column.key === 'status'">
                <span>
                  <!-- 与后端 AiCustomerServiceFileStatusEnum 对齐：0-上传中 1-待处理 2-向量化中 3-已完成 4-失败 -->
                  <a-tag color="processing" v-if="record.status === 0">上传中</a-tag>
                  <a-tag color="default" v-else-if="record.status === 1">待处理</a-tag>
                  <a-tag color="processing" v-else-if="record.status === 2">向量化中</a-tag>
                  <a-tag color="success" v-else-if="record.status === 3">已完成</a-tag>
                  <a-tag color="error" v-else-if="record.status === 4">失败</a-tag>
                </span>
              </template>
            </template>
          </a-table>
      </a-drawer>

      <!-- 删除 Markdown 问答文件确认框 -->
      <a-modal v-model:open="deleteMarkdownModelOpen" width="400px" :centered=true title="永久删除问答文件" ok-text="确认" ok-type="danger" cancel-text="取消"
      @ok="handleDeleteMarkdownModelOk()">
          <p>是否确认删除此 Markdown 问答文件？</p>
      </a-modal>

      <!-- 编辑 Markdown 问答文件模态框 -->
      <a-modal v-model:open="editMarkdownModelOpen" width="700px" :centered=true title="编辑问答文件" ok-text="提交" cancel-text="取消" @ok="handleEditMarkdownModelOk()">
          <div class="mt-7"></div>
        <a-form
          :model="editMarkdownRecord"
          :label-col="{ span: 4 }"
          :wrapper-col="{ span: 20 }"
          autocomplete="off"
        >
          <a-form-item
            label="ID"
            name="id"
          >
            <a-input v-model:value="editMarkdownRecord.id" disabled/>
          </a-form-item>
          <a-form-item
            label="文件名"
            name="originalFileName"
          >
            <a-input v-model:value="editMarkdownRecord.originalFileName" disabled/>
          </a-form-item>
          <a-form-item
            label="文件大小"
            name="fileSize"
          >
            <a-input v-model:value="editMarkdownRecord.fileSize" disabled/>
          </a-form-item>
          <a-form-item
            label="处理状态"
            name="status"
          >
                  <a-tag color="processing" v-if="editMarkdownRecord.status === 0">上传中</a-tag>
                  <a-tag color="default" v-else-if="editMarkdownRecord.status === 1">待处理</a-tag>
                  <a-tag color="processing" v-else-if="editMarkdownRecord.status === 2">向量化中</a-tag>
                  <a-tag color="success" v-else-if="editMarkdownRecord.status === 3">已完成</a-tag>
                  <a-tag color="error" v-else-if="editMarkdownRecord.status === 4">失败</a-tag>
          </a-form-item>
          <a-form-item
            label="创建时间"
            name="createTime"
          >
            <a-input v-model:value="editMarkdownRecord.createTime" disabled/>
          </a-form-item>
          <a-form-item
            label="更新时间"
            name="updateTime"
          >
            <a-input v-model:value="editMarkdownRecord.updateTime" disabled/>
          </a-form-item>
          <a-form-item
            label="备注"
            name="remark"
          >
            <a-textarea v-model:value="editMarkdownRecord.remark" 
            placeholder="请输入备注信息"
            :auto-size="{ minRows: 5, maxRows: 10 }"
            allow-clear show-count />
          </a-form-item>
        </a-form>
      </a-modal>

       <!-- 上传文件模态框 -->
      <a-modal v-model:open="uploadFileInfoModelOpen" width="700px" :centered=true title="文件上传" :footer="null">
			  
          <div class="mt-5"></div>
        <!-- 文件信息 -->
        <a-descriptions :column="1">
          <a-descriptions-item label="文件名">{{ selectedFile.name }}</a-descriptions-item>
          <a-descriptions-item label="文件大小">{{ filesize(selectedFile.size) }}</a-descriptions-item>
          <a-descriptions-item label="文件 MD5">
            <a-tag v-if="fileMd5"  color="blue">{{ fileMd5 }}</a-tag>
            <div v-else>
              <a-spin size="small" /> 计算中 {{ md5Progress }}%
              <a-progress :percent="md5Progress" size="small" :show-info="false" style="width: 220px" />
            </div>
          </a-descriptions-item>
        </a-descriptions>

              <!-- 上传按钮 -->
              <a-button
                type="primary"
                size="large"
                block
                :loading="uploading"
                :disabled="startingUpload"
                @click="handleStartUpload"
              >
                <template #icon>
                  <upload-outlined />
                </template>
                {{ uploadBtnText }}
              </a-button>

              <!-- 分片上传进度 -->
              <div v-if="uploadPhase === 'uploading' || uploadPhase === 'merging'" class="mt-3">
                <a-progress :percent="uploadPercent" />
                <div class="text-gray-500 text-xs mt-1">
                  {{ uploadPhaseText }}（{{ uploadedChunkCount }}/{{ totalChunkCount }} 片）
                </div>
              </div>

      </a-modal>


        <!-- 右下角浮动设置按钮 -->
      <div class="fixed top-4 right-4 z-10">
        <a-tooltip placement="left">
          <!-- Tooltip 提示文字 -->
          <template #title>
            <span>设置</span>
          </template>
          <!-- 设置按钮 -->
          <button class="w-10 h-10 rounded-full bg-white border border-gray-200 flex items-center justify-center cursor-pointer 
          shadow-xs hover:bg-gray-100 hover:shadow-xl transition-all duration-200" @click="showSettingsDrawer">
              <SvgIcon name="settings" customCss="w-5 h-5 text-gray-500"></SvgIcon>
          </button>
        </a-tooltip>
      </div>
        
        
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
                  <SvgIcon name="customer-service-logo" customCss="w-5 h-5"></SvgIcon>
                </div>
              </div>
              <!-- 回复的内容 -->
              <div class="p-1 mb-2 max-w-[90%]">
                <LoadingDots v-if="chat.loading" />
                <StreamMarkdownRender :content="chat.content" />
              </div>
            </div>
          </template>
        </div>

        <!-- 提问输入框 -->
        <ChatInputBox v-model="message" containerClass="sticky max-w-3xl mx-auto bg-white bottom-8 left-0 w-full"
          @sendMessage="sendMessage" placeholder="向小哈 AI 智能客服询问"  :showModelDropdown="false" :showNetworkSearch="false" />
      </div>
</template>

<script setup>
import { ref, onMounted, onBeforeUnmount, nextTick, watch ,h,computed,reactive} from 'vue'
// 注意：本组件内有局部变量 message（聊天消息），会遮蔽全局提示，
// 因此 antd 的提示对象重命名为 antdMessage 导入使用
import { message as antdMessage } from 'ant-design-vue'
import SvgIcon from '@/components/SvgIcon.vue'
import StreamMarkdownRender from '@/components/StreamMarkdownRender.vue'
import LoadingDots from '@/components/LoadingDots.vue'
import ChatInputBox from '@/components/ChatInputBox.vue'
import { useRoute,useRouter } from 'vue-router'
import { fetchEventSource } from '@microsoft/fetch-event-source'
import { UploadOutlined ,SearchOutlined, RedoOutlined} from '@ant-design/icons-vue'
import { findMarkdownFilePageList, uploadMarkdownFile, deleteMarkdownFile , updateMarkdownFile} from '@/api/customerService'
import { filesize } from 'filesize'
import { uploadFileWithChunks } from '@/utils/chunkUpload'


console.log('首页传递过来的消息: ', history.state?.firstMessage)

const route = useRoute()

const router = useRouter()

// 被删除的文件记录 ID
const deleteMarkdownId = ref(null)

// 上传文件按钮 Loading 动画
const uploadBtnLoading = ref(false)

// 输入的消息
const message = ref(history.state?.firstMessage || '')

// 聊天容器引用
const chatContainer = ref(null)

// 聊天记录
const chatList = ref([])

// 对话 ID
const chatId = ref(null)


// 隐藏的文件上传 input 引用
const fileInput = ref(null)

// 设置抽屉是否展示
const settingsDrawerOpen = ref(false)

// 总数据量
const total = ref(0)

// 表格加载状态
const loading = ref(false)


// 是否展示 “删除 Markdown 文件” 确认框
const deleteMarkdownModelOpen = ref(false)

// 是否展示 “编辑 Markdown 文件” 模态框
const editMarkdownModelOpen = ref(false)


// 返回首页
const jumpHomePage = () => {
  router.push({ name: 'Index' })
}


// 是否展示上传文件模态框
const uploadFileInfoModelOpen = ref(false)

// 上传的文件
const selectedFile = ref(null)

// 文件 MD5
const fileMd5 = ref('')
// MD5 计算进度（0~100）
const md5Progress = ref(0)
// 是否正在计算 MD5
const calculatingMd5 = ref(false)

// ===== 分片上传状态 =====
// 当前阶段：'' | checking | uploading | merging | done
const uploadPhase = ref('')
const uploading = ref(false)          // 整个上传过程是否进行中
const uploadedChunkCount = ref(0)     // 已上传分片数
const totalChunkCount = ref(0)        // 总分片数
const uploadPercent = computed(() =>
  totalChunkCount.value ? Math.round((uploadedChunkCount.value / totalChunkCount.value) * 100) : 0
)

// 按钮禁用条件：指纹还没算完 或 正在上传
const startingUpload = computed(() => !fileMd5.value || uploading.value || calculatingMd5.value)

const uploadBtnText = computed(() => {
  if (calculatingMd5.value) return '计算指纹中...'
  if (uploadPhase.value === 'checking') return '检查中...'
  if (uploadPhase.value === 'uploading') return `上传中 ${uploadPercent.value}%`
  if (uploadPhase.value === 'merging') return '合并中...'
  if (uploadPhase.value === 'done') return '上传完成'
  return '开始上传'
})

const uploadPhaseText = computed(() => {
  return uploadPhase.value === 'merging' ? '正在合并分片并触发向量化'
    : uploadPhase.value === 'checking' ? '正在检查断点续传状态' : '正在上传分片'
})
// 分片大小
const CHUNK_SIZE = 2 * 1024 * 1024 // 2MB 每分片

// 发送消息
const sendMessage = async () => {
  // 校验发送的消息不能为空
  if (!message.value.trim()) return

  // 将用户发送的消息添加到 chatList 聊天列表中
  const userMessage = message.value.trim()
  chatList.value.push({ role: 'user', content: userMessage })

  // 点击发送按钮后，清空输入框
  message.value = ''

  // 添加一个占位的回复消息
  chatList.value.push({ role: 'assistant', content: '你好呀！我是 “犬小哈项目实战专栏” 的 AI 智能客服，基于 Spring AI 开发，欢迎向我咨询项目相关问题哈 😁', loading: false})

  try {
    // 构建请求体
    const requestBody = {
      message: userMessage,
      chatId: chatId.value,
    }

    // 响应的回答
    let responseText = ''
    // 获取最后一条消息
    const lastMessage = chatList.value[chatList.value.length - 1]

    const controller = new AbortController()
    const signal = controller.signal

    fetchEventSource('/api/customer-service/chat/completion', {
      method: 'POST',
      signal: signal,
      headers: {
        'Content-Type': 'application/json',
        // Token 鉴权：与后端 xiaoha.auth.token / XIAOHA_AUTH_TOKEN 一致；
        // 后端未配置 token 时放行，此处留空不影响本地开发
        'X-Auth-Token': import.meta.env.VITE_AUTH_TOKEN || '',
      },
      body: JSON.stringify(requestBody),
      onmessage(msg) {
         
        console.log('SSE 事件名:', JSON.stringify(msg.event), '数据:', msg.data)

        if (msg.event === '') {
          // 收到第一条数据后设置 loading 为 false
          if (lastMessage.loading) {
              lastMessage.loading = false;
          }
          // 解析 JSON
          let parseJson = JSON.parse(msg.data)
          // 持续追加流式回答
          responseText += parseJson.v

          // 更新最后一条消息
          chatList.value[chatList.value.length - 1].content = responseText
          // 滚动到底部
          scrollToBottom()
        }
        else if (msg.event === 'close') {
          console.log('-- sse close')
          controller.abort();
        }
      },
      onerror(err) {
        throw err;    // 必须 throw 才能停止 
      }
    })
  } catch (error) {
    console.error('发送消息错误: ', error)
    // 提示用户 “请求出错”
    const lastMessage = chatList.value[chatList.value.length - 1]
    lastMessage.content = '抱歉，请求出错了，请稍后重试。'
    lastMessage.loading = false
    // 滚动到底部
    scrollToBottom()
  }
}

// 滚动到底部
const scrollToBottom = async () => {
  await nextTick() // 等待 Vue.js 完成 DOM 更新
  if (chatContainer.value) { // 若容器存在
    // 将容器的滚动条位置设置到最底部
    const container = chatContainer.value;
    container.scrollTop = container.scrollHeight;
  }
}


// 渲染 a-table 表格数据
const renderTableData = (pageNo, pageSize) => {
  // 设置 a-table 组件加载状态为 true
  loading.value = true

  const [startDate, endDate] = formState.startEndDate
  const startDateStr = startDate?.format('YYYY-MM-DD')
  const endDateStr = endDate?.format('YYYY-MM-DD')

  // 打印日志
  console.log(formState.fileName)
  console.log(startDateStr)
  console.log(endDateStr)

  // 请求分页接口
  findMarkdownFilePageList(pageNo, pageSize, formState.fileName, startDateStr, endDateStr).then(res => {
      if (res.data.success) {
        dataSource.value = res.data.data
        current.value = res.data.current
        total.value = res.data.total
      }
  }).finally(() => {
    // 设置 a-table 组件加载状态为 false
    loading.value = false    
  })
}




// 打开设置抽屉
const showSettingsDrawer = () => {
  settingsDrawerOpen.value = true

  renderTableData(current.value, pageSize.value)
}

// 关闭设置抽屉
const onSettingsDrawerClose = () => {
  settingsDrawerOpen.value = false
}


// 表格列
const columns = ref([
{
    title: '文件名称',
    dataIndex: 'originalFileName',
    key: 'originalFileName',
  },
  {
    title: '文件大小',
    dataIndex: 'fileSize',
    key: 'fileSize',
  },
  {
    title: '状态',
    dataIndex: 'status',
    key: 'status',
  },
  {
    title: '创建时间',
    dataIndex: 'createTime',
    key: 'createTime',
  },
  {
    title: '更新时间',
    dataIndex: 'updateTime',
    key: 'updateTime',
  },
  {
    title: '备注',
    dataIndex: 'remark',
    key: 'remark',
  },
  {
    title: '操作',
    key: 'action',
  },
])

// 表格数据
const dataSource = ref([])

// 分页数据
// 当前页码
const current = ref(1)
// 每页展示数据量
const pageSize = ref(10)

const pagination = computed(() => ({
  total: total.value,
  current: current.value,
  pageSize: pageSize.value
}))

// 表格变化监听事件
const handleTableChange = (pageObj) => {

      renderTableData(pageObj.current, pageObj.pageSize)
}

// 搜索表单
const formState = reactive({
  fileName: '', // 文件名称
  startEndDate: [] // 起始、结束日期
})

// 搜索按钮点击事件
const handleSearch = () => {
   renderTableData(current.value, pageSize.value)
}

// 重置搜索表单
const handleReset = () => {
  formState.fileName = ''
  formState.startEndDate = []

  // 重置表单后，渲染第一页的数据
  renderTableData(1, pageSize.value)
}

// 触发文件选择对话框
const triggerFileUpload = () => {
  fileInput.value.click()
}

// 处理文件选择
const handleFileSelect = async (event) => {
  const file = event.target.files[0]
 
  // 保存上传的文件
  selectedFile.value = file


  if (file) {
    console.log('已选择 Markdown 文件:', file.name)
    
    // 展示上传文件模态框
    uploadFileInfoModelOpen.value = true

    antdMessage.info('开始计算文件 MD5 值...')
    // 异步计算，主线程不阻塞，页面照常响应
    calculateMD5(file).catch(() => {
      // 失败已在 calculateMD5 内部提示，这里只兜底避免未捕获异常
    })

    // 表单对象
    // let formData = new FormData()
    // 添加 file 字段，并将文件传入 
    // formData.append('file', file)

    // 显示上传按钮的 Loading 动画
    // uploadBtnLoading.value = true

  //   uploadMarkdownFile(formData).then((res) => {
  //       // 响参失败，提示错误消息
  //       if (!res.data.success) {
  //         message.warning(res.data.message)
  //         return
  //       }

  //       message.success('上传成功')

  //       // 重新渲染列表数据
  //       renderTableData(1, pageSize.value)
  //   }).finally(() => {
  //     // 隐藏上传按钮的 Loading 动画
  //     uploadBtnLoading.value = false
  //   })
  }
}

// 展示 “删除 Markdown 文件” 确认框
const showDeleteMarkdownModel = (id) => {
  // 展示确认框
  deleteMarkdownModelOpen.value = true
  // 保存被删除的文件记录 ID
  deleteMarkdownId.value = id

  console.log('当前被删除的 Markdown 文件 ID 为：' + deleteMarkdownId.value)
}

// “删除 Markdown 文件” 确认框确认按钮点击事件
const handleDeleteMarkdownModelOk = () => {
  // 调用后端删除接口
  deleteMarkdownFile(deleteMarkdownId.value).then(res => {
        // 响参失败，提示错误消息
        if (!res.data.success) {
          antdMessage.warning(res.data.message)
          return
        }

        antdMessage.success('删除成功')

        // 隐藏确认框
        deleteMarkdownModelOpen.value = false

        // 重新渲染列表数据
        renderTableData(1, pageSize.value)
  })
}

// 展示 “编辑 Markdown 文件” 模态框
const showEditMarkdownModel = (record) => {
  // 展示模态框
  editMarkdownModelOpen.value = true
  // 保存被编辑的文件记录
  editMarkdownRecord.id = record.id
  editMarkdownRecord.originalFileName = record.originalFileName
  editMarkdownRecord.fileSize = record.fileSize
  editMarkdownRecord.status = record.status
  editMarkdownRecord.createTime = record.createTime
  editMarkdownRecord.updateTime = record.updateTime
  editMarkdownRecord.remark = record.remark

  console.log('当前被编辑的 Markdown 文件记录为：')
  console.log(editMarkdownRecord)
}

// 被编辑的文件记录
const editMarkdownRecord = reactive({
  id: null,
  originalFileName: '',
  fileSize: '',
  status: null,
  createTime: '',
  updateTime: '',
  remark: ''
})

// 编辑模态框 “提交” 按钮事件
const handleEditMarkdownModelOk = () => {
  updateMarkdownFile(editMarkdownRecord).then(res => {
        // 响参失败，提示错误消息
        if (!res.data.success) {
          antdMessage.warning(res.data.message)
          return
        }

        antdMessage.success('更新成功')

        // 隐藏模态框
        editMarkdownModelOpen.value = false

        // 重新渲染列表数据
        renderTableData(current.value, pageSize.value)
  })
}

// 点击“开始上传”：秒传检查 -> 并发上传缺失分片 -> 合并
const handleStartUpload = async () => {
  const file = selectedFile.value
  if (!file || !fileMd5.value) {
    antdMessage.warning('请先选择文件并等待 MD5 计算完成')
    return
  }

  uploading.value = true
  uploadedChunkCount.value = 0

  try {
    const result = await uploadFileWithChunks(file, fileMd5.value, {
      onPhase: (phase) => { uploadPhase.value = phase },
      onProgress: (uploaded, total) => {
        uploadedChunkCount.value = uploaded
        totalChunkCount.value = total
      }
    })

    if (result.instant) {
      antdMessage.success('秒传成功！服务器已存在相同文件')
    } else {
      antdMessage.success(`上传成功，共 ${totalChunkCount.value} 个分片已合并，正在后台向量化`)
    }

    // 上传完成后刷新列表 + 关闭模态框
    uploadFileInfoModelOpen.value = false
    renderTableData(current.value, pageSize.value)
  } catch (err) {
    antdMessage.error('上传失败：' + (err.message || '请查看控制台'))
    console.error('分片上传失败：', err)
  } finally {
    uploading.value = false
    // 重置，允许下一次上传
    setTimeout(() => {
      uploadPhase.value = ''
      uploadedChunkCount.value = 0
      totalChunkCount.value = 0
    }, 1500)
  }
}

// 计算文件 MD5（抽样 + Web Worker）
// 说明：这里是「秒传指纹」，不是严格意义上的全文件 MD5。
// 只读首片 + 中间抽样片 + 尾片，再混入文件大小与文件名，
// 同一文件每次计算结果一致（满足秒传/断点续传要求），碰撞概率可忽略。
const calculateMD5 = (file) => {
  return new Promise((resolve, reject) => {
    calculatingMd5.value = true
    md5Progress.value = 0
    fileMd5.value = ''

    // Vite 原生支持的 Worker 引入方式，构建时会自动单独打包
    const worker = new Worker(new URL('../utils/md5Worker.js', import.meta.url), {
      type: 'module'
    })

    worker.onmessage = (e) => {
      const { md5, progress, error } = e.data

      if (error) {
        antdMessage.error(error)
        calculatingMd5.value = false
        worker.terminate()
        reject(new Error(error))
        return
      }

      if (progress !== undefined) {
        md5Progress.value = progress
      }

      if (md5) {
        fileMd5.value = md5
        calculatingMd5.value = false
        antdMessage.success('MD5计算完成')
        worker.terminate() // 算完立刻回收，避免 Worker 泄漏
        resolve(md5)
      }
    }

    worker.onerror = (err) => {
      antdMessage.error('MD5计算失败')
      calculatingMd5.value = false
      worker.terminate()
      reject(err)
    }

    worker.postMessage(file)
  })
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
  scrollbar-color: rgba(0, 0, 0, 0.2) transparent;
  /* 自定义滚动条颜色 */
}

/* 解决按钮中图标没有垂直居中问题 */
:where(.css-dev-only-do-not-override-1p3hq3p).ant-btn >span {
    display: inline-flex;
}

</style>
