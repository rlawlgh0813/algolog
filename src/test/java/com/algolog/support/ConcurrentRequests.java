// Author: Jiho Kim <rlawlgh0813@gmail.com>
package com.algolog.support;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

public final class ConcurrentRequests {

    private ConcurrentRequests() {
    }

    /**
     * 같은 요청을 count 개 스레드에서 한꺼번에 보내고 HTTP 상태 코드를 모아 돌려준다.
     * 모든 스레드가 준비된 뒤에 출발시켜 요청이 실제로 겹치게 한다.
     */
    public static List<Integer> statuses(int count, Callable<Integer> request) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(count);
        CountDownLatch ready = new CountDownLatch(count);
        CountDownLatch start = new CountDownLatch(1);

        try {
            List<Future<Integer>> futures = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    return request.call();
                }));
            }

            ready.await();
            start.countDown();

            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> future : futures) {
                statuses.add(future.get(30, TimeUnit.SECONDS));
            }
            return statuses;
        } finally {
            executor.shutdownNow();
        }
    }
}
