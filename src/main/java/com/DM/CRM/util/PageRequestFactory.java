package com.DM.CRM.util;

import com.DM.CRM.dto.responseDto.PageResponse;

import java.util.List;

/** One place for the paging rules: page starts at 0, size is 1..100. */
public final class PageRequestFactory {

    private PageRequestFactory() {
    }

    /** For short lists that the service already returns whole. Large tables must page in the query. */
    public static <T> PageResponse<T> slice(List<T> all, int page, int size) {
        int s = Math.min(Math.max(size, 1), 100);
        int p = Math.max(page, 0);
        int from = (int) Math.min((long) p * s, all.size());
        int to = Math.min(from + s, all.size());
        int totalPages = (all.size() + s - 1) / s;
        return new PageResponse<>(all.subList(from, to), p, s, all.size(), totalPages, to >= all.size());
    }
}