package com.nosih.engine.skills

import com.nosih.core.learn.skills.SkillFetch
import com.nosih.core.net.NetProxy
import com.nosih.engine.nosih.NosihAgentBridge
import okhttp3.OkHttpClient
import java.io.IOException
import java.util.concurrent.TimeUnit

/** 导入技能下载用的那一份 [SkillFetch]:走设置 › 网络代理(和调模型同一套)。 */
object SkillSources {
    val fetch: SkillFetch by lazy {
        SkillFetch(
            NetProxy.shared.client(
                OkHttpClient.Builder()
                    .connectTimeout(20, TimeUnit.SECONDS)
                    .readTimeout(60, TimeUnit.SECONDS)
                    .addInterceptor { chain ->
                        val url = chain.request().url.toString()
                        if (NosihAgentBridge.isExternalNetworkBlocked(url)) {
                            throw IOException("External network blocked in offline mode")
                        }
                        chain.proceed(chain.request())
                    },
            ),
        )
    }
}
