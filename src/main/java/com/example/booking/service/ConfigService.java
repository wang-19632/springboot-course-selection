package com.example.booking.service;

import java.time.LocalDateTime;
import java.util.Map;

public interface ConfigService {

    /**
     * 读一个配置，不存在返回 null
     * @param key
     * @return
     */
    String get(String key);

    /**
     * 读全部，按key升序
     * @return
     */
    Map<String, String> listAll();

    /**
     * 改选课时间窗，open必须早于 close
     * @param open
     * @param close
     */
    void updateSelectionWindow(LocalDateTime open, LocalDateTime close);

    /**
     * 时间窗校验
     * @param key
     * @return
     */
    LocalDateTime getDateTime(String key);
}
