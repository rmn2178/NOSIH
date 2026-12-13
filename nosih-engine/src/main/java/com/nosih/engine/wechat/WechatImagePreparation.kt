package com.nosih.engine.wechat

import com.nosih.engine.channel.PreparedInboundImage
import com.nosih.engine.channel.prepareInboundImage
import com.nosih.core.cap.wechat.WechatDownloadedImage

internal fun prepareWechatImage(image: WechatDownloadedImage): PreparedWechatImage =
    prepareInboundImage(image.bytes, image.extension)
