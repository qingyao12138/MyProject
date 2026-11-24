import { defineStore } from 'pinia'
import { ref } from 'vue'
import { getUserInfo } from '../api/user'

/**
 * 登录态与权限。
 *
 * permissions 是"当前账号的有效权限码"，由后端在登录与 /user/info 时算好返回。
 * 它只用于前端渲染（菜单、按钮、路由守卫），不是安全边界——真正的判定在
 * 后端每次请求从库里加载的 PERM: 权限上。所以即使有人改 localStorage 把菜单
 * 解锁出来，接口仍会 403。
 */
export const useUserStore = defineStore('user', () => {
  const token = ref(localStorage.getItem('token') || '')
  const userInfo = ref(null)
  const role = ref(localStorage.getItem('role') || '')
  const permissions = ref(readPermissions())

  function readPermissions() {
    try {
      const raw = localStorage.getItem('permissions')
      const list = raw ? JSON.parse(raw) : []
      return Array.isArray(list) ? list : []
    } catch (e) {
      return []
    }
  }

  function setPermissions(list) {
    permissions.value = Array.isArray(list) ? list : []
    localStorage.setItem('permissions', JSON.stringify(permissions.value))
  }

  function setToken(newToken, userRole, perms) {
    token.value = newToken
    role.value = userRole
    localStorage.setItem('token', newToken)
    localStorage.setItem('role', userRole)
    setPermissions(perms || [])
  }

  function clearToken() {
    token.value = ''
    role.value = ''
    userInfo.value = null
    permissions.value = []
    localStorage.removeItem('token')
    localStorage.removeItem('role')
    localStorage.removeItem('permissions')
  }

  async function fetchUserInfo() {
    try {
      const res = await getUserInfo()
      userInfo.value = res.data
      // 角色与权限以服务端为准：权限配置页改完，刷新页面即可看到新菜单，
      // 不必退出重登（token 里的角色快照只在登录那一刻有效）
      if (res.data?.roleName) {
        role.value = res.data.roleName
        localStorage.setItem('role', res.data.roleName)
      }
      if (Array.isArray(res.data?.permissions)) {
        setPermissions(res.data.permissions)
      }
    } catch (error) {
      console.error('获取用户信息失败', error)
    }
  }

  const isAdmin = () => role.value === 'ADMIN'
  const has = (code) => permissions.value.includes(code)
  const hasAny = (...codes) => codes.some((c) => permissions.value.includes(c))

  return {
    token,
    userInfo,
    role,
    permissions,
    setToken,
    setPermissions,
    clearToken,
    fetchUserInfo,
    isAdmin,
    has,
    hasAny
  }
})
