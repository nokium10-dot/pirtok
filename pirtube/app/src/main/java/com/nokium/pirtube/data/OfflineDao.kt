package com.nokium.pirtube.data
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
@Dao interface OfflineDao {
 @Query("SELECT * FROM offline_media ORDER BY createdAt DESC") fun observeAll():Flow<List<OfflineEntity>>
 @Insert suspend fun insert(item:OfflineEntity):Long
 @Query("DELETE FROM offline_media WHERE id=:id") suspend fun delete(id:Long)
}
