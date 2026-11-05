/**
 * 大文件分片上传编排：秒传 / 断点续传 / 并发上传 / 失败重试
 *
 * 与后端 ChunkUploadController 三个接口配合：
 *   1. POST /customer-service/md/chunk/check  —— 秒传检查 + 已传分片序号
 *   2. POST /customer-service/md/chunk/upload —— 单分片上传（multipart）
 *   3. POST /customer-service/md/chunk/merge  —— 合并 + 触发异步向量化
 *
 * 设计要点（面试可讲）：
 *   - 秒传：MD5 命中服务端已有记录，一个字节都不传
 *   - 断点续传：check 返回已传分片序号，只补传缺失的分片
 *   - 并发控制：并发池最多 3 片在飞（浏览器同域一般只允许 6 个连接，要留余量）
 *   - 失败重试：单片失败重试 3 次，指数退避
 *   - 指纹：由外部传入（抽样 MD5，在 Web Worker 里算，不阻塞主线程）
 */
import { checkFileChunk, uploadFileChunk, mergeFileChunk } from '@/api/customerService'

// 每片 2MB（与后端无所谓约定，但前后端的总分片数必须一致）
const CHUNK_SIZE = 2 * 1024 * 1024
// 并发上限
const CONCURRENCY = 3
// 单片最大重试次数
const MAX_RETRY = 3

/**
 * 按固定大小切分文件
 */
export function sliceFile(file) {
  const chunks = []
  let cursor = 0
  while (cursor < file.size) {
    chunks.push(file.slice(cursor, Math.min(cursor + CHUNK_SIZE, file.size)))
    cursor += CHUNK_SIZE
  }
  return chunks
}

/**
 * 单分片上传（带重试）
 */
async function uploadChunkWithRetry(chunk, fileMd5, chunkIndex, totalChunks, fileName, fileSize) {
  for (let attempt = 1; attempt <= MAX_RETRY; attempt++) {
    try {
      const formData = new FormData()
      formData.append('file', chunk)
      formData.append('fileMd5', fileMd5)
      formData.append('chunkIndex', String(chunkIndex))
      formData.append('totalChunks', String(totalChunks))
      formData.append('fileName', fileName)
      // 正式表 file_size 是 NOT NULL 列，上传阶段就要写进度记录，必须带上文件总大小
      formData.append('fileSize', String(fileSize))

      const res = await uploadFileChunk(formData)
      if (!res.data?.success) throw new Error(res.data?.message || '分片上传失败')
      return
    } catch (err) {
      if (attempt === MAX_RETRY) throw err
      await new Promise((r) => setTimeout(r, 200 * attempt)) // 退避重试
    }
  }
}

/**
 * 并发池：最多 limit 个任务同时在飞，完成一个补一个
 */
async function runConcurrencyPool(indexes, limit, task) {
  const executing = new Set()
  for (const index of indexes) {
    const p = task(index).finally(() => executing.delete(p))
    executing.add(p)
    if (executing.size >= limit) {
      await Promise.race(executing)
    }
  }
  await Promise.all(executing)
}

/**
 * 分片上传总入口
 * @param {File} file 用户选择的文件
 * @param {string} fileMd5 已计算好的文件指纹（抽样 MD5，来自 Worker）
 * @param {object} callbacks
 *   - onPhase(phase)          阶段变化：checking|uploading|merging|done
 *   - onProgress(uploaded, total) 分片上传进度
 */
export async function uploadFileWithChunks(file, fileMd5, callbacks = {}) {
  const { onPhase = () => {}, onProgress = () => {} } = callbacks
  const fileName = file.name
  const chunks = sliceFile(file)
  const totalChunks = chunks.length

  // 1. 检查：秒传 or 断点续传
  onPhase('checking')
  const checkRes = await checkFileChunk({ fileMd5, fileName, fileSize: file.size, totalChunks })
  const checkData = checkRes.data?.data || {}

  // 1.1 秒传命中
  if (checkData.instantUpload) {
    onPhase('done')
    onProgress(totalChunks, totalChunks)
    return { instant: true, mdStorageId: checkData.mdStorageId, totalChunks }
  }

  // 1.2 断点续传：只补传缺失分片
  const uploadedSet = new Set(checkData.uploadedChunkIndexes || [])
  const pendingIndexes = chunks.map((_, i) => i).filter((i) => !uploadedSet.has(i))

  let uploaded = uploadedSet.size
  onProgress(uploaded, totalChunks)

  // 2. 并发上传缺失分片
  onPhase('uploading')
  await runConcurrencyPool(pendingIndexes, CONCURRENCY, async (index) => {
    await uploadChunkWithRetry(chunks[index], fileMd5, index, totalChunks, fileName, file.size)
    uploaded++
    onProgress(uploaded, totalChunks)
  })

  // 3. 全部到位，请求合并
  onPhase('merging')
  const mergeRes = await mergeFileChunk({ fileMd5, fileName, totalChunks: String(totalChunks) })

  onPhase('done')
  return { instant: false, ...(mergeRes.data?.data || {}), totalChunks }
}
