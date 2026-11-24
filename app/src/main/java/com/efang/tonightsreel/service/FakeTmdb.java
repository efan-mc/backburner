package com.efang.tonightsreel.service;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/*
    Local stand-in for TMDB. Searches and details answer from maps,
    anything not in a map gets a 404.
 */
class FakeTmdb implements AutoCloseable {

    record Reply(int status, String retryAfter, String body) {
        static Reply ok(String body) {
            return new Reply(200, null, body);
        }
    }

    final Map<String, Reply> searches = new ConcurrentHashMap<>();
    final Map<Integer, Reply> details = new ConcurrentHashMap<>();
    final AtomicInteger searchCalls = new AtomicInteger();
    final AtomicInteger detailCalls = new AtomicInteger();
    final AtomicInteger maxInFlight = new AtomicInteger();
    volatile long delayMillis;

    private final AtomicInteger inFlight = new AtomicInteger();
    private final HttpServer server;

    FakeTmdb() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/search/movie", exchange -> {
            searchCalls.incrementAndGet();
            String title = exchange.getRequestURI().getQuery().substring("query=".length()).replace('+', ' ');
            reply(exchange, searches.get(title));
        });
        server.createContext("/movie/", exchange -> {
            detailCalls.incrementAndGet();
            int id = Integer.parseInt(exchange.getRequestURI().getPath().substring("/movie/".length()));
            reply(exchange, details.get(id));
        });
        // One thread per request so slow replies overlap
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.start();
    }

    String base() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    void reset() {
        searches.clear();
        details.clear();
        searchCalls.set(0);
        detailCalls.set(0);
        maxInFlight.set(0);
        delayMillis = 0;
    }

    private void reply(HttpExchange exchange, Reply reply) throws IOException {
        maxInFlight.accumulateAndGet(inFlight.incrementAndGet(), Math::max);
        try {
            if (delayMillis > 0) Thread.sleep(delayMillis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            inFlight.decrementAndGet();
        }
        if (reply == null) reply = new Reply(404, null, "");
        if (reply.retryAfter() != null) exchange.getResponseHeaders().add("Retry-After", reply.retryAfter());
        byte[] bytes = reply.body().getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(reply.status(), bytes.length == 0 ? -1 : bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    @Override
    public void close() {
        server.stop(0);
    }
}