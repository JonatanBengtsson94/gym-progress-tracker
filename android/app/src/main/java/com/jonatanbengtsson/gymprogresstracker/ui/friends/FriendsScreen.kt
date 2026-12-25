package com.jonatanbengtsson.gymprogresstracker.ui.friends

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jonatanbengtsson.gymprogresstracker.R
import com.jonatanbengtsson.gymprogresstracker.data.Friend
import com.jonatanbengtsson.gymprogresstracker.ui.TitleWithTabs
import kotlin.uuid.Uuid

private enum class FriendsTab(@StringRes val title: Int) {
    Friends(R.string.friends_tab_friends),
    Feed(R.string.friends_tab_feed)
}

/** A tab with the user's friends and friend requests, and one with what the friends have logged. */
@Composable
fun FriendsScreen(
    onFriendClick: (Friend) -> Unit,
    onWorkoutClick: (friendId: Int, workoutId: Uuid) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by rememberSaveable { mutableStateOf(FriendsTab.Friends) }

    Column(modifier = modifier.fillMaxSize()) {
        TitleWithTabs(
            title = stringResource(R.string.friends_title),
            tabTitles = FriendsTab.entries.map { it.title },
            selectedIndex = selectedTab.ordinal,
            onSelect = { selectedTab = FriendsTab.entries[it] },
            modifier = Modifier.padding(top = 24.dp)
        )
        when (selectedTab) {
            FriendsTab.Friends -> FriendsSection(
                onFriendClick = onFriendClick,
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp)
            )
            FriendsTab.Feed -> FeedScreen(onWorkoutClick = onWorkoutClick, modifier = Modifier.weight(1f))
        }
    }
}
