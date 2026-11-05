import axios from "@/axios";

// 查询 Markdown 问答文件分页列表
// 注意：fileName/startDate/endDate 是筛选条件，页面调用处会传，不能从签名里漏掉，
//       否则解构请求体时引用未定义变量，直接 ReferenceError: fileName is not defined
export function findMarkdownFilePageList(current, size, fileName, startDate, endDate) {
    return axios.post("/customer-service/md/list", {current, size, fileName, startDate, endDate})
}

// 上传 Markdown 问答文件
export function uploadMarkdownFile(form) {
    return axios.post("/customer-service/md/upload", form)
}


// 删除 Markdown 问答文件
export function deleteMarkdownFile(id) {
    return axios.post("/customer-service/md/delete", { id })
}

// 修改 Markdown 问答文件
export function updateMarkdownFile(record) {
    return axios.post("/customer-service/md/update", record)
}

// 上传问答文件分片
// 注意1：axios 实例默认 timeout 只有 7s，大文件上传/合并必须单独放长超时
// 注意2：FormData 不要手动设 Content-Type，交给浏览器自动带 boundary，否则后端解析 multipart 会失败
export function uploadFileChunk(form) {
    return axios.post("/customer-service/md/chunk/upload", form, { timeout: 120000 })
}

// 分片上传前检查：秒传命中判断 + 返回已上传分片序号（断点续传据此只补传缺失分片）
export function checkFileChunk(data) {
    return axios.post("/customer-service/md/chunk/check", data, { timeout: 30000 })
}

// 全部分片到位后请求后端合并，并触发异步向量化
export function mergeFileChunk(data) {
    return axios.post("/customer-service/md/chunk/merge", data, { timeout: 600000 })
}



