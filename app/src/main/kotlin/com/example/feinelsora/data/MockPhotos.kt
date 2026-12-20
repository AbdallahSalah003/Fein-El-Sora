package com.example.feinelsora.data

import androidx.annotation.DrawableRes
import com.example.feinelsora.R

data class MockPhoto(
  val id: Int,
  @param:DrawableRes val imageRes: Int,
  val date: String,
  val description: String,
)

data class SearchFilter(
  val id: String,
  val label: String,
)

object MockPhotos {
  private val allPhotos: List<MockPhoto> =
    listOf(
      MockPhoto(
        id = 1,
        imageRes = R.drawable.photo_fishing_lake,
        date = "18 May 2025",
        description = "Sunset fishing at the lake",
      ),
      MockPhoto(
        id = 2,
        imageRes = R.drawable.photo_lake_boat,
        date = "12 May 2025",
        description = "Quiet morning on the boat",
      ),
      MockPhoto(
        id = 3,
        imageRes = R.drawable.photo_mountain_lake,
        date = "11 May 2025",
        description = "Mountain lake at sunrise",
      ),
      MockPhoto(
        id = 4,
        imageRes = R.drawable.photo_flowers,
        date = "24 Apr 2025",
        description = "Spring wildflowers",
      ),
      MockPhoto(
        id = 5,
        imageRes = R.drawable.photo_forest,
        date = "02 Mar 2025",
        description = "Trail through the pines",
      ),
      MockPhoto(
        id = 6,
        imageRes = R.drawable.photo_beach,
        date = "17 Jul 2025",
        description = "A quiet day at the beach",
      ),
      MockPhoto(
        id = 7,
        imageRes = R.drawable.photo_desert,
        date = "09 Oct 2024",
        description = "Golden dunes at sunset",
      ),
      MockPhoto(
        id = 8,
        imageRes = R.drawable.photo_city,
        date = "21 Dec 2025",
        description = "City lights at dusk",
      ),
      MockPhoto(
        id = 9,
        imageRes = R.drawable.photo_coffee,
        date = "05 Jan 2026",
        description = "Slow morning coffee",
      ),
      MockPhoto(
        id = 10,
        imageRes = R.drawable.photo_camping,
        date = "14 Aug 2025",
        description = "Camping under the stars",
      ),
    )

  val searchResults: List<MockPhoto> = allPhotos.take(6)

  val defaultFilters: List<SearchFilter> =
    listOf(
      SearchFilter(id = "fishing", label = "Fishing trip"),
      SearchFilter(id = "2025", label = "2025"),
    )
}
