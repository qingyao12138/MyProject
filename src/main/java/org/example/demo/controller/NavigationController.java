package org.example.demo.controller;

import lombok.RequiredArgsConstructor;
import org.example.demo.common.Result;
import org.example.demo.entity.Navigation;
import org.example.demo.service.NavigationService;
import org.example.demo.vo.NavigationVO;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/navigation")
@RequiredArgsConstructor
public class NavigationController {

    private final NavigationService navigationService;

    @GetMapping("/list")
    public Result<List<NavigationVO>> getNavigationList(@RequestParam(required = false) String keyword) {
        List<NavigationVO> list = navigationService.getNavigationList(keyword);
        return Result.success(list);
    }

    @GetMapping("/{id}")
    public Result<NavigationVO> getNavigationDetail(@PathVariable Long id) {
        NavigationVO vo = navigationService.getNavigationDetail(id);
        return Result.success(vo);
    }

    @PostMapping("/add")
    public Result<Void> addNavigation(@RequestBody Navigation navigation) {
        navigationService.addNavigation(navigation);
        return Result.success();
    }

    @PutMapping("/update")
    public Result<Void> updateNavigation(@RequestBody Navigation navigation) {
        navigationService.updateNavigation(navigation);
        return Result.success();
    }

    @DeleteMapping("/delete/{id}")
    public Result<Void> deleteNavigation(@PathVariable Long id) {
        navigationService.deleteNavigation(id);
        return Result.success();
    }
}