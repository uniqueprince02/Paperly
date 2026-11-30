package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.service.FileHelperService
import com.example.service.PdfService

class PdfWorkspaceViewModelFactory(
    private val pdfService: PdfService,
    private val fileHelper: FileHelperService
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return PdfWorkspaceViewModel(pdfService, fileHelper) as T
    }
}
