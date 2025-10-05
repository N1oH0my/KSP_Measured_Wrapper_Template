@file:Suppress("RedundantNullableReturnType")

package academy.kt

import academy.kt.model.User

class UserService(
    private val tokenService: TokenService
) {

    @Measured
    fun findUser(id: Int): User {
        tokenService.getToken()
        Thread.sleep(1000)
        return User("$id")
    }

    @Measured
    fun findUsers(): User {
        Thread.sleep(1000)
        return User("")
    }
}

class TokenService {

    @Measured
    fun getToken(): String {
        Thread.sleep(1000)
        return "ABCD"
    }
}

fun main() {
    val tokenService = TokenService()
    val userService = UserService(tokenService)

    val measuredService = MeasuredUserService(userService)
    val user = measuredService.findUser(12)
    // findUser from UserService took 2000 ms
    val user2 = measuredService.findUsers()
    // findUsers from UserService took 1000 ms

    val measuredTokenService = MeasuredTokenService(tokenService)
    val token = measuredTokenService.getToken()
    // getToken from TokenService took 1000 ms
}
