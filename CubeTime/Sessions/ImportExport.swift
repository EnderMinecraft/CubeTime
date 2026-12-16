//
//  ImportExport.swift
//  CubeTime
//
//  Created by Tim Xie on 18/02/24.
//

import SwiftUI
import UniformTypeIdentifiers

struct ImportFlow: View {
    @Environment(\.managedObjectContext) var managedObjectContext
    @Environment(\.horizontalSizeClass) var hSizeClass
    @EnvironmentObject var stopwatchManager: StopwatchManager
    @EnvironmentObject var exportViewModel: ExportViewModel

    @State private var showFileImporter = false

    var body: some View {
        ZStack {
            BackgroundColour()
                .ignoresSafeArea()

            switch exportViewModel.importFlowState {
            case .pickingFile:
                VStack(spacing: 24) {
                    Spacer()

                    Image(systemName: "square.and.arrow.down.on.square")
                        .font(.system(size: 52, weight: .semibold))
                        .foregroundColor(Color("accent"))

                    VStack(spacing: 8) {
                        Text("Import Sessions & Statistics")
                            .font(.title2.weight(.semibold))
                            .foregroundColor(Color("dark"))

                        Text("Supports CubeTime JSON, csTimer JSON, and CSV files.")
                            .font(.subheadline)
                            .foregroundColor(Color("grey"))
                            .multilineTextAlignment(.center)
                            .padding(.horizontal, 32)
                    }

                    CTButton(type: .coloured(nil), size: .large, onTapRun: {
                        showFileImporter = true
                    }) {
                        HStack {
                            Image(systemName: "folder")
                            Text("Choose File")
                        }
                    }

                    Spacer()
                }
                .padding()

            case .pickingSessions:
                VStack(spacing: 4) {
                    Text("Select Sessions to Import")
                        .font(.headline)
                        .frame(maxWidth: .infinity, alignment: .bottomLeading)
                        .padding(.top, 32)
                        .padding(.leading)

                    ScrollView {
                        VStack(spacing: 10) {
                            ForEach($exportViewModel.importedSessions) { $sessionItem in
                                ImportedSessionRow(item: $sessionItem)
                                    .padding(.horizontal)
                            }
                        }
                        .padding(.vertical, 8)
                        .padding(.bottom, 80)
                    }
                }
                .overlay(alignment: .bottomTrailing) {
                    let selectedCount = exportViewModel.importedSessions.filter { $0.isSelected }.count
                    CTButton(type: selectedCount == 0 ? .disabled : .coloured(nil), size: .large, onTapRun: {
                        exportViewModel.confirmImport(into: managedObjectContext, stopwatchManager: stopwatchManager)
                    }) {
                        HStack {
                            Text("Confirm Import")
                            Image(systemName: "arrow.forward")
                                .font(.subheadline)
                        }
                    }
                    .padding(.horizontal)
                    .padding(.bottom, UIDevice.deviceIsPad && hSizeClass == .regular ? 8 : (UIDevice.hasBottomBar ? 0 : nil))
                }

            case .finished(let result):
                ImportFlowFinished(result: result)
                    .environmentObject(exportViewModel)
            }
        }
        .navigationTitle("Import Sessions")
        .navigationBarTitleDisplayMode(.inline)
        .fileImporter(
            isPresented: $showFileImporter,
            allowedContentTypes: [.json, .commaSeparatedText, .plainText, .data],
            allowsMultipleSelection: false
        ) { result in
            switch result {
            case .success(let urls):
                if let url = urls.first {
                    exportViewModel.handleImportFile(url: url)
                }
            case .failure(let error):
                exportViewModel.importFlowState = .finished(.failure(error))
            }
        }
        .onAppear {
            exportViewModel.resetImport()
        }
    }
}

struct ImportedSessionRow: View {
    @Binding var item: ImportedSessionItem

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text(item.name)
                        .font(.title3.weight(.semibold))
                        .foregroundColor(Color("dark"))

                    HStack(spacing: 8) {
                        Text(PUZZLE_TYPES[safe: Int(item.scrambleType)]?.name ?? "3x3")
                        Text("•")
                        Text("\(item.solves.count) solves")
                        Text("•")
                        Text(item.sourceFormat.rawValue)
                    }
                    .font(.caption.weight(.medium))
                    .foregroundColor(Color("grey"))
                }

                Spacer()

                if item.isSelected {
                    Image(systemName: "checkmark.circle.fill")
                        .font(.body.weight(.semibold))
                        .foregroundStyle(Color("accent"), Color("overlay0"))
                        .padding(.trailing, 4)
                } else {
                    Image(systemName: "circle")
                        .font(.body.weight(.semibold))
                        .foregroundColor(Color("grey"))
                        .padding(.trailing, 4)
                }
            }

            if item.sourceFormat == .csv {
                HStack {
                    Text("Puzzle:")
                        .font(.caption.weight(.medium))
                        .foregroundColor(Color("grey"))

                    Picker("Puzzle", selection: $item.scrambleType) {
                        ForEach(Array(PUZZLE_TYPES.enumerated()), id: \.offset) { index, element in
                            Text(element.name).tag(Int32(index))
                        }
                    }
                    .pickerStyle(.menu)
                }
            }
        }
        .padding(12)
        .background(
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .fill(item.isSelected ? Color("indent1") : Color("overlay0"))
        )
        .onTapGesture {
            withAnimation(Animation.customDampedSpring) {
                item.isSelected.toggle()
            }
        }
    }
}

struct ImportFlowFinished: View {
    @EnvironmentObject var exportViewModel: ExportViewModel

    var result: Result<Int, Error>

    var body: some View {
        ZStack {
            GradientManager.getGradient(gradientSelected: 0, isStaticGradient: true)
                .opacity(0.64)
                .ignoresSafeArea()

            VStack(spacing: 32) {
                Group {
                    switch result {
                    case .success(let count):
                        VStack(spacing: 8) {
                            Text("Successfully imported!")
                                .font(.title2.weight(.semibold))

                            Text("\(count) solves imported.")
                                .font(.body.weight(.medium))
                        }

                    case .failure(let failure):
                        VStack(spacing: 8) {
                            Text("Oops! Import failed...")
                                .font(.title2.weight(.semibold))

                            Text("\(failure.localizedDescription)")
                                .font(.body.weight(.medium))
                                .multilineTextAlignment(.center)
                                .padding(.horizontal)
                        }
                    }
                }
                .foregroundColor(.white)

                CTButton(type: .mono, size: .large, onTapRun: { exportViewModel.showImport = false }) {
                    Text("Take me home")
                }
            }
        }
        .navigationBarTitleDisplayMode(.inline)
        .navigationBarBackButtonHidden()
    }
}

struct ExportFlowPickSessions: View {
    @EnvironmentObject var stopwatchManager: StopwatchManager
    @EnvironmentObject var tabRouter: TabRouter
    @EnvironmentObject var exportViewModel: ExportViewModel
    
    @Environment(\.horizontalSizeClass) var hSizeClass
    
    @State private var showNext = false
    
    let sessions: FetchedResults<Session>
    
    var body: some View {
        ZStack {
            BackgroundColour()
                .ignoresSafeArea()
            
            VStack(spacing: 4) {
                Text("Select Sessions for Export")
                    .font(.headline)
                    .frame(maxWidth: .infinity, alignment: .bottomLeading)
                    .padding(.top, 32)
                    .padding(.leading)
                
                VStack {
                    ScrollView {
                        ForEach(sessions) { session in
                            let selected = exportViewModel.selectedSessions.contains(session)
                            
                            SessionCardBase(item: session,
                                            pinned: false,
                                            sessionType: SessionType(rawValue: session.sessionType)!,
                                            name: session.name ?? "Unknown session name",
                                            scrambleType: Int(session.scrambleType),
                                            solveCount: 0,
                                            selected: selected,
                                            forExportUse: true)
                            .onTapGesture {
                                withAnimation(Animation.customDampedSpring) {
                                    if selected {
                                        exportViewModel.selectedSessions.remove(session)
                                    } else {
                                        exportViewModel.selectedSessions.insert(session)
                                    }
                                }
                            }
                            .padding(.horizontal)
                        }
                    }
                }
            }
            .navigationTitle("Export Sessions")
            .navigationBarTitleDisplayMode(.inline)
            .overlay(alignment: .bottomTrailing) {
                NavigationLink(destination: ExportFlowPickFormats().environmentObject(exportViewModel), isActive: $showNext) { EmptyView() }
                
                CTButton(type: exportViewModel.selectedSessions.count == 0 ? .disabled : .coloured(nil), size: .large, onTapRun: { exportViewModel.exportFlowState = .pickingFormats
                    showNext = true
                }) {
                    HStack {
                        Text("Continue")
                        
                        Image(systemName: "arrow.forward")
                            .font(.subheadline)
                    }
                }
                .padding(.horizontal)
                .padding(.bottom, UIDevice.deviceIsPad && hSizeClass == .regular ? 8 : (UIDevice.hasBottomBar ? 0 : nil))
            }
        }
    }
}


struct ExportFlowPickFormats: View {
    @EnvironmentObject var exportViewModel: ExportViewModel
    @State var showFilePathSave = false
    
    @State private var showNext = false
    
    @Environment(\.horizontalSizeClass) var hSizeClass
    
    
    var body: some View {
        let zippedArray = Array(zip(exportViewModel.allFormats.indices, exportViewModel.allFormats))
        
        ZStack {
            BackgroundColour()
                .ignoresSafeArea()
            
            VStack(spacing: 4) {
                Text("Select Export Types")
                    .font(.headline)
                    .frame(maxWidth: .infinity, alignment: .bottomLeading)
                    .padding(.top, 32)
                    .padding(.leading)
                
                VStack {
                    ForEach(zippedArray, id: \.0) { (_, format) in
                        let indexInSelected = exportViewModel.selectedFormats.firstIndex(where: {$0 === format})
                        
                        HStack {
                            Text(format.getName())
                                .font(.title3.weight(.semibold))
                                .foregroundColor(Color("dark"))
                            
                            Spacer()
                            
                            if indexInSelected != nil {
                                Image(systemName: "checkmark.circle.fill")
                                    .font(.body.weight(.semibold))
                                    .foregroundStyle(Color("accent"), Color("overlay0"))
                                    .padding(.trailing, 8)
                            }
                        }
                        .padding(10)
                        .background(
                            RoundedRectangle(cornerRadius: 12, style: .continuous)
                                .fill(indexInSelected != nil ? Color("indent1") : Color("overlay0"))
                        )
                        .padding(.horizontal)
                        
                        .onTapGesture {
                            withAnimation(Animation.customDampedSpring) {
                                if let indexInSelected {
                                    exportViewModel.selectedFormats.remove(at: indexInSelected)
                                } else {
                                    exportViewModel.selectedFormats.append(format)
                                }
                            }
                        }
                    }
                    
                    Spacer()
                }
            }
            .overlay(alignment: .bottomTrailing) {
                if case let ExportFlowState.finished(result) = exportViewModel.exportFlowState {
                    NavigationLink(destination: ExportFlowFinished(result: result).environmentObject(exportViewModel), isActive: Binding.constant(true)) { EmptyView() }
                }
                
                
                CTButton(type: exportViewModel.selectedFormats.count == 0 ? .disabled : .coloured(nil), size: .large, onTapRun: {
                    showFilePathSave = true
                    showNext = true
                }) {
                    HStack {
                        Text("Confirm Export")
                        
                        Image(systemName: "arrow.forward")
                    }
                }
                .padding(.horizontal)
                .padding(.bottom, UIDevice.deviceIsPad && hSizeClass == .regular ? 8 : (UIDevice.hasBottomBar ? 0 : nil))
            }
        }
        .fileExporter(isPresented: $showFilePathSave, documents: exportViewModel.selectedFormats, contentType: .data ,onCompletion: { result in
            exportViewModel.finishExport(result: result)
        })
    }
}


struct ExportFlowFinished: View {
    @EnvironmentObject var exportViewModel: ExportViewModel
    
    var result: Result<[URL], Error>
    
    var body: some View {
        ZStack {
            GradientManager.getGradient(gradientSelected: 0, isStaticGradient: true)
                .opacity(0.64)
                .ignoresSafeArea()
            
            VStack(spacing: 32) {
                Group {
                    switch result {
                    case .success:
                        Text("Successfully exported!")
                            .font(.title2.weight(.semibold))
                        
                    case .failure(let failure):
                        VStack(spacing: 8) {
                            Text("Oops! Export failed...")
                                .font(.title2.weight(.semibold))
                            
                            Text("\(failure.localizedDescription)")
                                .font(.body.weight(.medium))
                        }
                    }
                }
                .foregroundColor(.white)

                CTButton(type: .mono, size: .large, onTapRun: { exportViewModel.showExport = false }) {
                    Text("Take me home")
                }
            }
        }
        .navigationBarTitleDisplayMode(.inline)
        .navigationBarBackButtonHidden()
    }
}
