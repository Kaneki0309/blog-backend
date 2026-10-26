package com.example.blog.util;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.concurrent.TimeUnit;

@Component
public class RedisUtil {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    // 构造器注入（和你之前 ArticleService / UserService 一个风格）
    public RedisUtil(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /* ========== 字符串操作 ========== */

    /** 写入字符串，永不过期 */
    public void set(String key, String value) {
        redisTemplate.opsForValue().set(key, value);
    }

    public boolean setIfAbsent(String key, String value, long timeout, TimeUnit unit) {
        return Boolean.TRUE.equals(redisTemplate.opsForValue().setIfAbsent(key, value, timeout, unit));
    }

    public long increment(String key) {
        Long v = redisTemplate.opsForValue().increment(key);
        return v == null ? 0L : v;
    }


    /** 写入字符串，并指定过期时间（最常用：缓存都带 TTL） */
    public void set(String key, String value, long timeout, TimeUnit unit) {
        redisTemplate.opsForValue().set(key, value, timeout, unit);
    }
    /** 按模式批量删 key（缓存失效用；生产用 scan，本地学习用 keys 即可） */
    public void deleteByPattern(String pattern) {
        Set<String> keys = redisTemplate.keys(pattern);
        if (keys != null && !keys.isEmpty()) {
            redisTemplate.delete(keys);
        }
    }


    /** 读取字符串，key 不存在返回 null */
    public String get(String key) {
        return redisTemplate.opsForValue().get(key);
    }

    /** key 是否存在（Boolean 是包装类，可能为 null，用 TRUE.equals 防空指针） */
    public boolean hasKey(String key) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(key));
    }

    /** 删除 key，成功返回 true */
    public boolean delete(String key) {
        return Boolean.TRUE.equals(redisTemplate.delete(key));
    }

    /** 给已有 key 续期，成功返回 true */
    public boolean expire(String key, long timeout, TimeUnit unit) {
        return Boolean.TRUE.equals(redisTemplate.expire(key, timeout, unit));
    }

    /** 查看剩余过期秒数：-1=永不过期，-2=key 不存在 */
    public long getExpire(String key) {
        return redisTemplate.getExpire(key, TimeUnit.SECONDS);
    }

    /* ========== 对象操作（存 JSON） ========== */

    /** 把任意对象序列化成 JSON 存入（T3 列表缓存 / T4 详情缓存用） */
    public void setObject(String key, Object value, long timeout, TimeUnit unit) throws Exception {
        redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(value), timeout, unit);
    }

    /** 取单对象，如 Article（clazz 传 Article.class） */
    public <T> T getObject(String key, Class<T> clazz) throws Exception {
        String json = redisTemplate.opsForValue().get(key);
        return json == null ? null : objectMapper.readValue(json, clazz);
    }

    /** 取集合，如 List<Article>（泛型擦除，必须用 TypeReference 保住类型） */
    public <T> T getObject(String key, TypeReference<T> typeRef) throws Exception {
        String json = redisTemplate.opsForValue().get(key);
        return json == null ? null : objectMapper.readValue(json, typeRef);
    }
}
