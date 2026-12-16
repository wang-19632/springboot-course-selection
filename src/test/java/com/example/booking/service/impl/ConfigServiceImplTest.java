package com.example.booking.service.impl;

import com.example.booking.entity.SystemConfig;
import com.example.booking.mapper.SystemConfigMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConfigServiceImplTest {

    @Mock
    private SystemConfigMapper systemConfigMapper;

    @InjectMocks
    private ConfigServiceImpl service;

    @Test
    @DisplayName("选课时间窗：open 晚于 close 被拒绝，不写库")
    void updateWindow_openAfterClose_rejected() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 15, 12, 0);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.updateSelectionWindow(now.plusHours(1), now));

        assertEquals("开始时间不能晚于结束时间", ex.getMessage());
        verify(systemConfigMapper, never()).insert(any(SystemConfig.class));
        verify(systemConfigMapper, never()).updateById(any(SystemConfig.class));
    }

    @Test
    @DisplayName("选课时间窗：两个 key 都不存在时按 yyyy-MM-dd HH:mm:ss 格式新建")
    void updateWindow_insertsFormattedValues() {
        when(systemConfigMapper.selectById(anyString())).thenReturn(null);

        service.updateSelectionWindow(LocalDateTime.of(2026, 12, 1, 0, 0), LocalDateTime.of(2026, 12, 31, 23, 59));

        ArgumentCaptor<SystemConfig> captor = ArgumentCaptor.forClass(SystemConfig.class);
        verify(systemConfigMapper, times(2)).insert(captor.capture());
        List<SystemConfig> inserted = captor.getAllValues();
        assertEquals("selection_open", inserted.get(0).getConfigKey());
        assertEquals("2026-12-01 00:00:00", inserted.get(0).getConfigValue());
        assertEquals("selection_close", inserted.get(1).getConfigKey());
        assertEquals("2026-12-31 23:59:00", inserted.get(1).getConfigValue());
    }

    @Test
    @DisplayName("选课时间窗：已存在的 key 走更新")
    void updateWindow_updatesExisting() {
        SystemConfig open = new SystemConfig("selection_open", "2026-11-01 00:00:00", null, null);
        when(systemConfigMapper.selectById("selection_open")).thenReturn(open);
        when(systemConfigMapper.selectById("selection_close")).thenReturn(null);

        service.updateSelectionWindow(LocalDateTime.of(2026, 12, 1, 0, 0), LocalDateTime.of(2026, 12, 31, 23, 59));

        verify(systemConfigMapper).updateById(open);
        assertEquals("2026-12-01 00:00:00", open.getConfigValue());
        verify(systemConfigMapper, times(1)).insert(any(SystemConfig.class));
    }

    @Test
    @DisplayName("读时间：格式正确能解析")
    void getDateTime_valid_parses() {
        when(systemConfigMapper.selectById("selection_open"))
                .thenReturn(new SystemConfig("selection_open", "2026-12-01 08:30:00", null, null));

        assertEquals(LocalDateTime.of(2026, 12, 1, 8, 30), service.getDateTime("selection_open"));
    }

    @Test
    @DisplayName("读时间：配置缺失或值被改脏时返回 null 而不是 500")
    void getDateTime_missingOrDirty_returnsNull() {
        when(systemConfigMapper.selectById("missing")).thenReturn(null);
        when(systemConfigMapper.selectById("dirty"))
                .thenReturn(new SystemConfig("dirty", "not-a-date", null, null));

        assertNull(service.getDateTime("missing"));
        assertNull(service.getDateTime("dirty"));
    }

    @Test
    @DisplayName("读配置：缺失返回 null，全部读取转成 Map")
    void getAndListAll() {
        when(systemConfigMapper.selectById("nothing")).thenReturn(null);
        when(systemConfigMapper.selectById("selection_open"))
                .thenReturn(new SystemConfig("selection_open", "2026-12-01 00:00:00", null, null));
        when(systemConfigMapper.selectList(null)).thenReturn(List.of(
                new SystemConfig("selection_open", "2026-12-01 00:00:00", null, null),
                new SystemConfig("max_credits", "25", null, null)
        ));

        assertNull(service.get("nothing"));
        assertEquals("2026-12-01 00:00:00", service.get("selection_open"));
        Map<String, String> all = service.listAll();
        assertEquals("25", all.get("max_credits"));
        assertEquals("2026-12-01 00:00:00", all.get("selection_open"));
    }
}
