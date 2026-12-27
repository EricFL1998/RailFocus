package com.hsr.railfocus.domain.usecase

import com.hsr.railfocus.domain.repository.JourneyStore
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

/**
 * 取消旅程 UseCase
 * 
 * 取消正在进行或暂停的旅程，不记录到访问历史
 */
class CancelJourneyUseCase @Inject constructor(
    private val journeyRepository: JourneyStore,
) {
    /**
     * 取消旅程
     * 
     * @param journeyId 旅程ID
     * @param actualDurationMin 取消时已专注的分钟数
     * @param delayMinutes 晚点分钟数
     * @return true表示成功，false表示失败
     */
    suspend operator fun invoke(journeyId: String, actualDurationMin: Int = 0, delayMinutes: Int = 0): Boolean {
        return try {
            // 由同一条条件更新判断是否仍在进行，避免与手表或后台结算竞争。
            journeyRepository.cancelJourney(journeyId, actualDurationMin, delayMinutes)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }
}
