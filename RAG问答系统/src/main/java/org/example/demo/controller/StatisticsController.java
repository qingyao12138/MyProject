package org.example.demo.controller;

import lombok.RequiredArgsConstructor;
import org.example.demo.common.Result;
import org.example.demo.service.StatisticsService;
import org.example.demo.vo.StatisticsVO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/statistics")
@RequiredArgsConstructor
public class StatisticsController {

    private final StatisticsService statisticsService;

    @GetMapping
    public Result<StatisticsVO> getStatistics() {
        StatisticsVO vo = statisticsService.getStatistics();
        return Result.success(vo);
    }
}