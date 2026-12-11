package org.example.demo.service;

import org.example.demo.entity.Navigation;
import org.example.demo.vo.NavigationVO;

import java.util.List;

public interface NavigationService {

    /**
     * 获取办事导航列表
     */
    List<NavigationVO> getNavigationList(String keyword);

    /**
     * 获取办事导航详情
     */
    NavigationVO getNavigationDetail(Long id);

    /**
     * 添加办事导航
     */
    void addNavigation(Navigation navigation);

    /**
     * 更新办事导航
     */
    void updateNavigation(Navigation navigation);

    /**
     * 删除办事导航
     */
    void deleteNavigation(Long id);
}