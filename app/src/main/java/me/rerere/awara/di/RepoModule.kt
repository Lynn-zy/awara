package me.rerere.awara.di

import me.rerere.awara.data.SettingKeys
import me.rerere.awara.data.image.ImageGallery
import me.rerere.awara.data.lastseen.LastSeenStore
import me.rerere.awara.data.playback.PlaybackPositionRepository
import me.rerere.awara.data.playback.PlaybackPositionStore
import me.rerere.awara.data.repo.CommentRepo
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.data.source.AppUpdatePreferences
import me.rerere.awara.data.user.UserBlocker
import me.rerere.awara.data.user.UserBlocklist
import me.rerere.awara.ui.component.iwara.BrowseMode
import me.rerere.awara.ui.component.iwara.BrowseModeStore
import me.rerere.awara.util.TrustedExternalLinkStore
import me.rerere.compose_setting.preference.mmkvPreference
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val repoModule = module {
    // 独立于账号状态持久化，登出时不清除本机名单。
    single {
        UserBlocklist(
            readText = { mmkvPreference.getString("local.user_blocklist", "").orEmpty() },
            writeText = { mmkvPreference.putString("local.user_blocklist", it) },
            readHidesContent = {
                mmkvPreference.getBoolean(SettingKeys.HIDES_BLOCKED_CONTENT, true)
            },
            writeHidesContent = { mmkvPreference.putBoolean(SettingKeys.HIDES_BLOCKED_CONTENT, it) },
        )
    }

    // 外链已信任站点白名单，跨账号共用且登出不清除。
    single {
        TrustedExternalLinkStore(
            readText = { mmkvPreference.getString("local.trusted_external_sites", "").orEmpty() },
            writeText = { mmkvPreference.putString("local.trusted_external_sites", it) },
        )
    }

    // 与设置页共享自动检查更新开关及忽略版本号键值。
    single {
        AppUpdatePreferences(
            readAutoCheckEnabled = { mmkvPreference.getBoolean(SettingKeys.AUTO_CHECK_UPDATE, true) },
            readIgnoredVersion = {
                mmkvPreference.getString(SettingKeys.IGNORED_UPDATE_VERSION, "").orEmpty()
            },
            writeIgnoredVersion = { version ->
                mmkvPreference.putString(SettingKeys.IGNORED_UPDATE_VERSION, version)
            },
        )
    }

    // 所有列表共用一个浏览方式，切换后同时通知各页。
    single {
        BrowseModeStore(
            readValue = {
                mmkvPreference.getInt(SettingKeys.BROWSE_MODE, BrowseMode.Paged.value)
            },
            writeValue = { mmkvPreference.putInt(SettingKeys.BROWSE_MODE, it) },
        )
    }

    // 和偏好设置存在一起，清理缓存时不会丢。
    single {
        LastSeenStore(
            readText = { key -> mmkvPreference.getString(key, "").orEmpty() },
            writeText = { key, text -> mmkvPreference.putString(key, text) },
        )
    }

    // 与播放器共用同一进度仓储单例，确保历史页清理与播放读写共享同一把锁。
    single<PlaybackPositionRepository> { PlaybackPositionStore.default }

    single { UserRepo(get()) }
    single { UserBlocker(get(), get()) }

    single { MediaRepo(get(), get()) }
    single { get<MediaRepo>().likeChanges }

    single { CommentRepo(get()) }

    single { ImageGallery(androidContext(), get()) }
}
