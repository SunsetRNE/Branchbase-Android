package com.branchbase.ui.profile

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** 419：`ProfileCache` 是有上限的内存缓存，超过上限淘汰最久未访问的条目。 */
class ProfileCacheCapTest {

    @Test
    fun profileCacheEvictsOldestBeyondLimit() {
        // 用独立前缀，避免影响同包其它用例读到的全局缓存
        repeat(40) { ProfileCache.put("cap-test-$it", "{}") }
        assertNull("最旧的条目应被淘汰", ProfileCache.get("cap-test-0", Long.MAX_VALUE))
        assertNotNull("最新的条目必须还在", ProfileCache.get("cap-test-39", Long.MAX_VALUE))
    }
}
