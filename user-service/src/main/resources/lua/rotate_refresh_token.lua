-- ✅ Возвращаем ЧИСЛО (0 или 1), не таблицу!
local old_token = redis.call('GET', KEYS[1])
if not old_token then
    return 0  -- Token not found
end

local revoked = redis.call('EXISTS', KEYS[3])
if revoked == 1 then
    return 0  -- Token revoked
end

redis.call('DEL', KEYS[1])
redis.call('SET', KEYS[2], ARGV[1], 'EX', ARGV[2])
redis.call('SET', KEYS[3], "1", 'EX', ARGV[3])

return 1  -- Success