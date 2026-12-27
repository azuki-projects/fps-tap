package com.tap.fps.performance;

import java.util.ArrayDeque;

public class ObjectPool<T> {
    public interface Factory<T> {
        T create();
    }

    private final ArrayDeque<T> pool = new ArrayDeque<>();
    private final Factory<T> factory;
    private final int maxSize;

    public ObjectPool(int initialCapacity, int maxSize, Factory<T> factory) {
        this.factory = factory;
        this.maxSize = maxSize;
        for (int i = 0; i < initialCapacity; i++) {
            pool.addLast(factory.create());
        }
    }

    public T acquire() {
        T item = pool.pollLast();
        return item != null ? item : factory.create();
    }

    public void release(T item) {
        if (item != null && pool.size() < maxSize) {
            pool.addLast(item);
        }
    }
}
