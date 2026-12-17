package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "scans")
data class ScanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val sourceLabel: String,
    val filePath: String,
    val vertexCount: Int,
    val triangleCount: Int,
    val widthMm: Float,
    val depthMm: Float,
    val heightMm: Float,
    val volumeCm3: Float,
    val isWatertight: Boolean,
    val createdAtMs: Long = System.currentTimeMillis()
)
