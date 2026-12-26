package me.rerere.awara.data.lastseen

import android.app.Activity
import android.app.Application
import android.os.Bundle

/** 把应用的打开、离开和返回告诉 [store]，由它判断是不是新的一次浏览。 */
class VisitLifecycleCallbacks(private val store: LastSeenStore) :
    Application.ActivityLifecycleCallbacks {
    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        // 后台下载会让进程一直活着，划掉应用再打开时对象还在，要在这里重新开始
        if (savedInstanceState == null) store.startVisit()
    }

    override fun onActivityStarted(activity: Activity) = store.onAppReturned()

    override fun onActivityStopped(activity: Activity) = store.onAppLeft()

    override fun onActivityResumed(activity: Activity) = Unit

    override fun onActivityPaused(activity: Activity) = Unit

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

    override fun onActivityDestroyed(activity: Activity) = Unit
}
