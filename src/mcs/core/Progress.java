package mcs.core;

@FunctionalInterface
public interface Progress {
    /**
     * status 为 null 表示状态文案不变；total <= 0 表示进度未知。
     */
    void report(String status, long done, long total);
}
