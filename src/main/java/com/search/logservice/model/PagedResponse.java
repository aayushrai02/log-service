package com.search.logservice.model;

import java.util.List;

public class PagedResponse<T> {

    private final List<T> data;
    private final int page;
    private final int size;
    private final long total;

    public PagedResponse(List<T> data, int page, int size, long total) {
        this.data = data;
        this.page = page;
        this.size = size;
        this.total = total;
    }

    public List<T> getData() { return data; }
    public int getPage() { return page; }
    public int getSize() { return size; }
    public long getTotal() { return total; }
}
