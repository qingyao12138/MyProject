import { defineStore } from 'pinia'
import { ref } from 'vue'
import { getUserInfo } from '../api/user'

export const useUserStore = defineStore('user', () => {
  const token = ref(localStorage.getItem('token') || '')
  const userInfo = ref(null)
  const role = ref(localStorage.getItem('role') || '')

  function setToken(newToken, userRole) {
    token.value = newToken
    role.value = userRole
    localStorage.setItem('token', newToken)
    localStorage.setItem('role', userRole)
  }

  function clearToken() {
    token.value = ''
    role.value = ''
    userInfo.value = null
    localStorage.removeItem('token')
    localStorage.removeItem('role')
  }

  async function fetchUserInfo() {
    try {
      const res = await getUserInfo()
      userInfo.value = res.data
    } catch (error) {
      console.error('获取用户信息失败', error)
    }
  }

  const isAdmin = () => role.value === 'ADMIN'

  return {
    token,
    userInfo,
    role,
    setToken,
    clearToken,
    fetchUserInfo,
    isAdmin
  }
})