// 博客系统通用JavaScript功能
// 包含页面交互、表格效果、确认删除等通用功能

// 页面加载完成后执行
document.addEventListener('DOMContentLoaded', function() {
    // 为所有表格添加悬停效果
    const tables = document.querySelectorAll('.table');
    tables.forEach(table => {
        const rows = table.querySelectorAll('tbody tr');
        rows.forEach(row => {
            // 鼠标进入行时添加背景色
            row.addEventListener('mouseenter', () => {
                row.style.backgroundColor = '#f8fafc';
            });
            // 鼠标离开行时恢复原始背景色
            row.addEventListener('mouseleave', () => {
                row.style.backgroundColor = '';
            });
        });
    });
});

// 确认删除操作
// 在执行删除操作前显示确认对话框
// @param message {string} - 确认对话框中显示的消息
// @returns {boolean} - 用户确认删除返回true，取消删除返回false
function confirmDelete(message) {
    return confirm(message || '确定要删除这项内容吗？此操作不可恢复！');
}