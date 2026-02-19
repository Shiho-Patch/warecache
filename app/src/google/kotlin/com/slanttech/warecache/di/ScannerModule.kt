// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Slant Tech
package com.slanttech.warecache.di

import com.slanttech.warecache.scanner.BarcodeAnalyzer
import com.slanttech.warecache.scanner.MlKitBarcodeAnalyzer
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class ScannerModule {
    @Binds
    @Singleton
    abstract fun bindBarcodeAnalyzer(impl: MlKitBarcodeAnalyzer): BarcodeAnalyzer
}
