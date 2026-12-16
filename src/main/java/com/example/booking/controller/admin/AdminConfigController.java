package com.example.booking.controller.admin;

import com.example.booking.annotation.OpLog;
import com.example.booking.annotation.RequireRole;
import com.example.booking.common.Result;
import com.example.booking.constant.UserRole;
import com.example.booking.dto.SelectionWindowDTO;
import com.example.booking.service.ConfigService;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/admin/config")
@Slf4j
@RequireRole(UserRole.ADMIN)
public class AdminConfigController {

    @Autowired
    private ConfigService configService;

    /**
     * 返回全部的配置
     * @return
     */
    @GetMapping
    public Result<Map<String ,String>> isaAll(){
        log.info("返回全部的配置");
       return Result.ok( configService.listAll());
    }

    /**
     * 改选课时间窗
     */
    @OpLog("修改选课时间窗")
    @PutMapping("/selection-window")
    public Result<Void> updateSelectionWindow(@RequestBody @Valid SelectionWindowDTO selectionWindowDTO){
        log.info("改选课时间窗");
        configService.updateSelectionWindow(selectionWindowDTO.getOpen(),selectionWindowDTO.getClose());
        return Result.ok(null);
    }


}
