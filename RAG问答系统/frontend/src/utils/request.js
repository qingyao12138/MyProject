import axios from 'axios'
import { ElMessage } from 'element-plus'
import router from '../router'
import { API_BASE } from './apiBase'

const request = axios.create({
  baseURL: API_BASE,
  timeout: 30000
})

// 请求拦截器
request.interceptors.request.use(
  config => {
    const token = localStorage.getItem('token')
    if (token) {
      config.headers.Authorization = `Bearer ${token}`
    }
    return config
  },
  error => {
    return Promise.reject(error)
  }
)

// 响应拦截器
request.interceptors.response.use(
  response => {
    const res = response.data
    if (res.code !== 200) {
      ElMessage.error(res.message || '请求失败')
      return Promise.reject(new Error(res.message))
    }
    return res
  },
  error => {
    if (error.response) {
      switch (error.response.status) {
        case 401:
          // 登录接口的 401 是"账号或密码错误"，必须回显后端文案；
          // 其余接口才走"登录已过期/请先登录"的分支
          if ((error.config?.url || '').includes('/auth/login')) {
            ElMessage.error(error.response.data?.message || '用户名或密码错误')
            break
          }
          // 本地有 token 说明是过期/失效，没有则是一直没登录。
          // 两种情况混用「请先登录」会让刚登录过的人以为登录没生效
          if (localStorage.getItem('token')) {
            ElMessage.error('登录已过期，请重新登录')
          } else {
            ElMessage.error('请先登录')
          }
          localStorage.removeItem('token')
          localStorage.removeItem('role')
          localStorage.removeItem('permissions')
          router.push('/login')
          break
        case 403:
          ElMessage.error('没有权限')
          break
        default:
          ElMessage.error(error.response.data?.message || '请求失败')
      }
    } else {
      ElMessage.error('网络错误')
    }
    return Promise.reject(error)
  }
)

export default request