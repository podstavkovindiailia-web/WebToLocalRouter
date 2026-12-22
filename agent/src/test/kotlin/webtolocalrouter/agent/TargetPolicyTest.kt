package webtolocalrouter.agent

import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TargetPolicyTest {

    @Test
    fun `allows only listed targets`() {
        val policy = TargetPolicy("shop:80, blog:*")
        assertTrue(policy.allows("shop", 80))
        assertTrue(policy.allows("Blog", 3000))
        assertFalse(policy.allows("shop", 22))
        assertFalse(policy.allows("router.lan", 80))
    }

    @Test
    fun `a star allows everything`() = assertTrue(TargetPolicy("*").allows("anything", 1))

    @Test
    fun `rejects empty and malformed rules`() {
        assertFailsWith<IllegalArgumentException> { TargetPolicy(" , ") }
        assertFailsWith<IllegalArgumentException> { TargetPolicy("shop") }
    }
}
