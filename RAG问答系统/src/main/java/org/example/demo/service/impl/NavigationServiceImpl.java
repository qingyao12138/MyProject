package org.example.demo.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.example.demo.entity.Navigation;
import org.example.demo.mapper.NavigationMapper;
import org.example.demo.service.NavigationService;
import org.example.demo.vo.NavigationVO;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class NavigationServiceImpl implements NavigationService {

    private final NavigationMapper navigationMapper;

    @Override
    public List<NavigationVO> getNavigationList(String keyword) {
        LambdaQueryWrapper<Navigation> wrapper = new LambdaQueryWrapper<>();

        if (StringUtils.hasText(keyword)) {
            wrapper.like(Navigation::getTitle, keyword)
                    .or()
                    .like(Navigation::getDepartment, keyword);
        }

        wrapper.orderByDesc(Navigation::getCreateTime);

        List<Navigation> list = navigationMapper.selectList(wrapper);
        return list.stream().map(this::toVO).collect(Collectors.toList());
    }

    @Override
    public NavigationVO getNavigationDetail(Long id) {
        Navigation navigation = navigationMapper.selectById(id);
        if (navigation == null) {
            throw new RuntimeException("办事导航不存在");
        }
        return toVO(navigation);
    }

    @Override
    public void addNavigation(Navigation navigation) {
        navigationMapper.insert(navigation);
    }

    @Override
    public void updateNavigation(Navigation navigation) {
        navigationMapper.updateById(navigation);
    }

    @Override
    public void deleteNavigation(Long id) {
        navigationMapper.deleteById(id);
    }

    private NavigationVO toVO(Navigation navigation) {
        NavigationVO vo = new NavigationVO();
        vo.setId(navigation.getId());
        vo.setTitle(navigation.getTitle());
        vo.setSteps(navigation.getSteps());
        vo.setMaterials(navigation.getMaterials());
        vo.setDepartment(navigation.getDepartment());
        vo.setContact(navigation.getContact());
        vo.setSource(navigation.getSource());
        vo.setCreateTime(navigation.getCreateTime());
        return vo;
    }
}