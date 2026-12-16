package com.example.booking.service.impl;

import com.example.booking.entity.SystemConfig;
import com.example.booking.mapper.SystemConfigMapper;
import com.example.booking.service.ConfigService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class ConfigServiceImpl implements ConfigService {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private SystemConfigMapper systemConfigMapper;


    /**
     * 读一个配置，不存在返回 null
     *
     * @param key
     * @return
     */
    @Override
    public String get(String key) {
        SystemConfig systemConfig = systemConfigMapper.selectById(key);
        if (systemConfig == null) {
            return null;
        }
        return systemConfig.getConfigValue();
    }

    /**
     * 读全部，按key升序
     *
     * @return
     */
    @Override
    public Map<String, String> listAll() {
        List<SystemConfig> list = systemConfigMapper.selectList(null);
        HashMap<String, String> map = new HashMap<>();
        list.stream()
                .sorted((a, b) -> a.getConfigKey().compareTo(b.getConfigKey()))
                .forEach(c -> map.put(c.getConfigKey(), c.getConfigValue()));
        return map;
    }

    /**
     * 改选课时间窗，open必须早于 close
     *
     * @param open
     * @param close
     */
    @Transactional
    @Override
    public void updateSelectionWindow(LocalDateTime open, LocalDateTime close) {
        if(open.isAfter(close)){
            throw new IllegalArgumentException("开始时间不能晚于结束时间");
        }
        save("selection_open", open.format(FMT));
        save("selection_close",close.format(FMT));
    }

    /**
     * 时间窗校验
     *
     * @param key
     * @return
     */
    @Override
        public LocalDateTime getDateTime(String key) {
            SystemConfig config = systemConfigMapper.selectById(key);
            if (config == null || config.getConfigValue() == null) {
                return null;                      // 顺便防 NPE
            }
            try {
                return LocalDateTime.parse(config.getConfigValue(), FMT);
            } catch (DateTimeParseException e) {
                return null;                      // 配置被改脏时不要 500
            }
    }

    /**
     * 保存key，value
     * @param key
     * @param value
     */
    private void save(String key, String value){
        SystemConfig config = systemConfigMapper.selectById(key);
        //不存在就创建
        if(config==null){
            SystemConfig systemConfig = new SystemConfig(key, value, null, null);
            systemConfigMapper.insert(systemConfig);
        }
        //存在就更新
        else{
            config.setConfigValue(value);
            systemConfigMapper.updateById(config);
        }
    }
}
