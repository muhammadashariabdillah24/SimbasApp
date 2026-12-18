package com.example.simbasapp.di

import android.content.Context
import com.example.simbasapp.data.SimbasRepository
import com.example.simbasapp.data.remote.supabase.SupabaseClientProvider

object Injection {
    fun provideRepository(@Suppress("UNUSED_PARAMETER") context: Context): SimbasRepository {
        val supabaseClient = SupabaseClientProvider.client
        return SimbasRepository.getInstance(supabaseClient)
    }
}
