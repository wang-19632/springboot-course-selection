package com.example.booking.controller;

import com.example.booking.annotation.RequireRole;
import com.example.booking.common.Result;
import com.example.booking.constant.UserRole;
import com.example.booking.mapper.CourseMapper;
import com.example.booking.vo.CourseCheckVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/diagnostic")
@Slf4j
@RequireRole(UserRole.ADMIN)
public class DiagnosticController {

    @Autowired
    private CourseMapper courseMapper;

    @GetMapping("/enrolled-consistency")
    Result<List<CourseCheckVO>> checkEnrolledConsistency(){
        log.info("查出货不对板的课程");
        List<CourseCheckVO> vos = courseMapper.selectEnrolledMismatch();
        return Result.ok(vos);
    }
}
