package com.hsr.railfocus.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MapLayerOrderTest {

    private fun simulateAdd(stack: MutableList<String>, layerId: String) {
        val belowId = findInsertBelowLayerId(layerId, stack.toSet())
        if (belowId == null) {
            stack.add(layerId)
        } else {
            val idx = stack.indexOf(belowId)
            stack.add(idx, layerId)
        }
    }

    @Test
    fun routeLayersAddedAfterOriginCircleAlwaysStayBelowOriginCircle() {
        val stack = mutableListOf<String>()
        // 1. 首页先添加起点圆圈三层
        simulateAdd(stack, "current-location-outer")
        simulateAdd(stack, "current-location-ring")
        simulateAdd(stack, "current-location-inner")

        // 2. 进入选择路线后创建路线三层、途经站、终点图钉与站名药丸
        simulateAdd(stack, "route-glow-outer")
        simulateAdd(stack, "route-casing")
        simulateAdd(stack, "route-layer")
        simulateAdd(stack, "stations-layer")
        simulateAdd(stack, "destination-layer")
        simulateAdd(stack, "highlighted-pill-layer")

        assertEquals(
            listOf(
                "route-glow-outer",
                "route-casing",
                "route-layer",
                "stations-layer",
                "current-location-outer",
                "current-location-ring",
                "current-location-inner",
                "destination-layer",
                "highlighted-pill-layer",
            ),
            stack,
        )
    }

    @Test
    fun reAddingOriginCircleAfterFocusScreenRestoresExactOrder() {
        val stack = mutableListOf<String>()
        simulateAdd(stack, "route-glow-outer")
        simulateAdd(stack, "route-casing")
        simulateAdd(stack, "route-layer")
        simulateAdd(stack, "destination-layer")
        simulateAdd(stack, "highlighted-pill-layer")
        simulateAdd(stack, "train-layer")

        // 退出专注回到选路页，移除列车、重新添加起点圆圈与总旅程叠加线
        stack.remove("train-layer")
        simulateAdd(stack, "current-location-outer")
        simulateAdd(stack, "current-location-ring")
        simulateAdd(stack, "current-location-inner")
        simulateAdd(stack, "overlay-routes-glow")
        simulateAdd(stack, "overlay-routes-layer")
        simulateAdd(stack, "overlay-routes-core")

        assertEquals(
            listOf(
                "overlay-routes-glow",
                "overlay-routes-layer",
                "overlay-routes-core",
                "route-glow-outer",
                "route-casing",
                "route-layer",
                "current-location-outer",
                "current-location-ring",
                "current-location-inner",
                "destination-layer",
                "highlighted-pill-layer",
            ),
            stack,
        )
    }

    @Test
    fun unknownLayerAppendsToTop() {
        assertNull(findInsertBelowLayerId("custom-layer", setOf("current-location-outer")))
    }
}
