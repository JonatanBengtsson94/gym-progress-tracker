package com.jonatanbengtsson.liftnotes.data

import org.json.JSONObject
import java.time.Instant

/** Something the user [userId] has logged. */
data class LoggedBy<T>(val userId: Int, val value: T)

/** An object the backend sends with the user who logged it, and [parse] reading what it is. */
fun <T> JSONObject.toLoggedBy(parse: (JSONObject) -> T) = LoggedBy(getInt("user_id"), parse(this))

/**
 * The query string that has the backend list what the users [userIds] have logged: at most [limit]
 * things, leaving out those from after [until], if they aren't null.
 */
fun userListQuery(userIds: Collection<Int>, until: Instant? = null, limit: Int? = null): String =
    (userIds.map { "user_id=$it" } + listOfNotNull(until?.let { "until=$it" }, limit?.let { "limit=$it" }))
        .joinToString("&", prefix = "?")
