import SparkMD5 from 'spark-md5'

// 分片大小，与上传时的分片保持一致（2MB）
const CHUNK_SIZE = 2 * 1024 * 1024

// 抽样片数：只取首片 + 中间若干片 + 尾片，避免全文件读取
const SAMPLE_COUNT = 6

/**
 * 挑选参与 MD5 计算的分片索引
 * 分片总数小于等于抽样数时直接全量计算（小文件无所谓，且保证结果稳定）
 */
function pickSampleIndexes(total) {
  if (total <= SAMPLE_COUNT) {
    return Array.from({ length: total }, (_, i) => i)
  }

  const step = (total - 1) / (SAMPLE_COUNT - 1)
  const set = new Set()
  for (let i = 0; i < SAMPLE_COUNT; i++) {
    set.add(Math.round(i * step))
  }
  return Array.from(set).sort((a, b) => a - b)
}

self.onmessage = (e) => {
  const file = e.data
  try {
    const chunks = Math.ceil(file.size / CHUNK_SIZE)
    const samples = pickSampleIndexes(chunks)

    const spark = new SparkMD5.ArrayBuffer()
    // 先混入文件大小与文件名，进一步降低抽样带来的碰撞概率
    // 注意：SparkMD5.ArrayBuffer.append 只接受 ArrayBuffer/TypedArray，
    // 传字符串会直接抛异常，必须用 TextEncoder 转换
    spark.append(new TextEncoder().encode(file.size + '_' + file.name))

    const fileReader = new FileReader()
    let i = 0

    fileReader.onload = (ev) => {
      spark.append(ev.target.result)
      i++

      if (i < samples.length) {
        self.postMessage({ progress: Math.round((i / samples.length) * 100) })
        loadNext()
      } else {
        self.postMessage({ progress: 100, md5: spark.end() })
      }
    }

    fileReader.onerror = () => {
      self.postMessage({ error: 'MD5 计算失败' })
    }

    const loadNext = () => {
      const start = samples[i] * CHUNK_SIZE
      const end = Math.min(start + CHUNK_SIZE, file.size)
      fileReader.readAsArrayBuffer(file.slice(start, end))
    }

    loadNext()
  } catch (err) {
    // 任何异常都回传主线程，避免 worker 静默死亡导致进度永远卡住
    self.postMessage({ error: 'MD5 计算异常: ' + err.message })
  }
}
