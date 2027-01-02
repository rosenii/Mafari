/*
 * Copyright © 2026 rosenii. All rights reserved.
 * 未经版权所有者书面许可，不得复制、修改或分发。
 */

package com.rosenii.mafari.browser

/**
 * 智能取色：状态栏填充条和网页作为一个整体上移。收起量 0..top（像素）。
 * 手指先推这个整体，推满 [top] 之后网页才开始自己滚动；下拉时网页先滚回顶部，再展开填充条。
 */
internal object StatusCollapse {
    /** [up] 是手指本次上移的像素（下移为负）；返回新的收起量 */
    fun drag(collapse: Float, up: Float, top: Float, scrollY: Int, scrollable: Boolean): Float {
        // 网页已经滚开，或整页滚不动（短页面、内部容器滚动）时不接管手势
        if (scrollY > 0 || (!scrollable && collapse == 0f)) return collapse
        return (collapse + up).coerceIn(0f, top)
    }
}
