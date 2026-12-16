package com.example.booking.common;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.Data;

import java.util.List;

/**
 * 统一分页返回结构
 */
@Data
public class PageResult<T> {
    private long total;                //总记录数
    private long page;                //当前页
    private long size;               //每页条数
    private List<T> records;        //当前页数据

    public static<T> PageResult<T> of(Page<T> page){
        PageResult<T> result = new PageResult<>();
        result.total= page.getTotal();
        result.page = page.getCurrent();
        result.size = page.getSize();
        result.records = page.getRecords();

        return result;
    }
}
