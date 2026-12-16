//
//  ExportViewModel.swift
//  CubeTime
//
//  Created by rgn on 2/19/24.
//

import SwiftUI
import Foundation
import UniformTypeIdentifiers
import Combine
import CoreData
import ZIPFoundation
import libxml2

enum ExportFlowState {
    case pickingSessions
    case pickingFormats
    case finished(Result<[URL], Error>)
}

enum ImportFlowState {
    case pickingFile
    case pickingSessions
    case finished(Result<Int, Error>)
}

enum ImportSourceFormat: String {
    case cubetimeJSON = "CubeTime JSON"
    case csTimerJSON = "csTimer JSON"
    case csv = "CSV"
}

struct ImportedSolveItem: Identifiable {
    let id = UUID()
    let time: Double
    let penalty: Penalty
    let comment: String?
    let scramble: String
    let scrambleType: Int32?
    let date: Date
    let phases: [Double]?
}

struct ImportedSessionItem: Identifiable {
    let id = UUID()
    var name: String
    var sessionType: SessionType
    var scrambleType: Int32
    var pinned: Bool
    var target: Double?
    var phaseCount: Int16?
    var solves: [ImportedSolveItem]
    var isSelected: Bool = true
    let sourceFormat: ImportSourceFormat
}

enum ImportError: LocalizedError {
    case fileReadFailed
    case unsupportedFormat
    case noSessionsFound

    var errorDescription: String? {
        switch self {
        case .fileReadFailed:
            return String(localized: "Could not read the selected file.")
        case .unsupportedFormat:
            return String(localized: "Unsupported file format. Please select a CubeTime JSON, csTimer JSON, or CSV file.")
        case .noSessionsFound:
            return String(localized: "No valid sessions or solves were found in this file.")
        }
    }
}

class ExportFormat: ReferenceFileDocument {
    func getName() -> String {
        fatalError()
    }

    static var readableContentTypes: [UTType] = [.data]

    required init(configuration: ReadConfiguration) throws {
        fatalError()
    }

    init() {}

    func fileWrapper(snapshot: Set<Session>, configuration: WriteConfiguration) throws -> FileWrapper {
        fatalError()
    }

    var selectedSessions: Set<Session> = []

    func snapshot(contentType: UTType) throws -> Set<Session> {
        return selectedSessions
    }
}

class CSVExportFormat: ExportFormat {
    override func getName() -> String {
        return String(localized: "CSV (generic)")
    }

    static var _readableContentTypes: [UTType] = [.commaSeparatedText]

    override func fileWrapper(snapshot: Set<Session>, configuration: WriteConfiguration) throws -> FileWrapper {
        let isoFormatter = ISO8601DateFormatter()

        func doCSV(session: Session) -> FileWrapper {
            var csv = "Time,Penalty,Comment,Scramble,Date"
            let solves = (session.solves?.allObjects as? [Solve] ?? []).sorted {
                ($0.date ?? .distantPast) < ($1.date ?? .distantPast)
            }
            for solve in solves {
                let pen = Penalty(rawValue: solve.penalty)?.exportName() ?? ""
                let comment = (solve.comment ?? "").replacingOccurrences(of: "\"", with: "\"\"")
                let scramble = (solve.scramble ?? "").replacingOccurrences(of: "\"", with: "\"\"")
                let dateStr = solve.date.map { isoFormatter.string(from: $0) } ?? ""
                csv += "\n\(solve.time),\(pen),\"\(comment)\",\"\(scramble)\",\(dateStr)"
            }
            let wrapper = FileWrapper(regularFileWithContents: csv.data(using: .utf8)!)
            wrapper.preferredFilename = "CubeTime - \(session.name ?? "Session").csv"
            return wrapper
        }

        if self.selectedSessions.count == 1 {
            return doCSV(session: self.selectedSessions.first!)
        } else {
            var wrappers: [String: FileWrapper] = [:]

            func uniqueFilename(base: String) -> String {
                var candidate = "\(base).csv"
                var counter = 0
                while wrappers[candidate] != nil {
                    counter += 1
                    candidate = "\(base) (\(counter)).csv"
                }
                return candidate
            }

            for session in selectedSessions {
                let csv = doCSV(session: session)
                let filename = uniqueFilename(base: session.name ?? "Session")
                wrappers[filename] = csv
            }
            let wrapper = FileWrapper(directoryWithFileWrappers: wrappers)
            wrapper.preferredFilename = "CubeTime Export (CSV)"
            return wrapper
        }
    }
}

let metaInf = ##"""
<?xml version="1.0" encoding="UTF-8"?>
<manifest:manifest xmlns:manifest="urn:oasis:names:tc:opendocument:xmlns:manifest:1.0" manifest:version="1.2">
 <manifest:file-entry manifest:full-path="/" manifest:version="1.2" manifest:media-type="application/vnd.oasis.opendocument.spreadsheet"/>
 <manifest:file-entry manifest:full-path="content.xml" manifest:media-type="text/xml"/>
 <manifest:file-entry manifest:full-path="styles.xml" manifest:media-type="text/xml"/>
</manifest:manifest>
"""##.data(using: .utf8)!

let styles = ##"""
<?xml version="1.0" encoding="UTF-8"?>
<office:document-styles xmlns:style="urn:oasis:names:tc:opendocument:xmlns:style:1.0" xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" xmlns:number="urn:oasis:names:tc:opendocument:xmlns:datastyle:1.0">'
  <office:styles>
    <number:date-style style:name="NUMFMT_DATE">
      <number:month/>
      <number:text>/</number:text>
      <number:day/>
      <number:text>/</number:text>
      <number:year number:style="long"/>
      <number:text> </number:text>
      <number:hours/>
      <number:text>:</number:text>
      <number:minutes number:style="long"/>
      <number:text> </number:text>
      <number:am-pm/>
    </number:date-style>
  </office:styles>
</office:document-styles>
"""##.data(using: .utf8)!

class ODSExportFormat: ExportFormat {
    override func getName() -> String {
        return String(localized: "ODF (MS Excel/Google Sheets)")
    }

    static var _readableContentTypes: [UTType] = [.zip]

    override func fileWrapper(snapshot: Set<Session>, configuration: WriteConfiguration) throws -> FileWrapper {
        let numberFormatter = NumberFormatter()
        numberFormatter.numberStyle = .decimal

        let dateFormatter = DateFormatter()
        dateFormatter.locale = Locale(identifier: "en_US_POSIX")
        dateFormatter.dateFormat = "yyyy-MM-dd'T'HH:mm:ss"

        let dateFormatterPretty = DateFormatter()
        dateFormatterPretty.locale = Locale(identifier: "en_US_POSIX")
        dateFormatterPretty.dateFormat = "M/d/yyyy h:mm a"

        let archive = try Archive(accessMode: .create)
        let mimetype = "application/vnd.oasis.opendocument.spreadsheet"
        try archive.addEntry(with: "mimetype", data: mimetype.data(using: .utf8)!)
        let buf = libxml2.xmlBufferCreate()!

        func writeCell(writer: xmlTextWriterPtr, content: String?, type: String = "string") {
            libxml2.xmlTextWriterStartElement(writer, "table:table-cell")
            libxml2.xmlTextWriterWriteAttribute(writer, "office:value-type", type)
            if let content, type == "float" {
                libxml2.xmlTextWriterWriteAttribute(writer, "office:value", content)
            }
            libxml2.xmlTextWriterWriteAttribute(writer, "calcext:value-type", type)
            if let content {
                libxml2.xmlTextWriterWriteElement(writer, "text:p", content)
            }
            libxml2.xmlTextWriterEndElement(writer)
        }

        func writeCell(writer: xmlTextWriterPtr, date: Date) {
            libxml2.xmlTextWriterStartElement(writer, "table:table-cell")
            libxml2.xmlTextWriterWriteAttribute(writer, "table:style-name", "CELL_DATE")
            libxml2.xmlTextWriterWriteAttribute(writer, "office:value-type", "date")
            libxml2.xmlTextWriterWriteAttribute(writer, "office:date-value", dateFormatter.string(from: date))
            libxml2.xmlTextWriterWriteAttribute(writer, "calcext:value-type", "date")
            libxml2.xmlTextWriterWriteElement(writer, "text:p", dateFormatterPretty.string(from: date))
            libxml2.xmlTextWriterEndElement(writer)
        }

        let writer = libxml2.xmlNewTextWriterMemory(buf, 0)!
        libxml2.xmlTextWriterStartDocument(writer, "1.0", "UTF-8", nil)
        libxml2.xmlTextWriterStartElement(writer, "office:document-content")
        libxml2.xmlTextWriterWriteAttribute(writer, "xmlns:office", "urn:oasis:names:tc:opendocument:xmlns:office:1.0")
        libxml2.xmlTextWriterWriteAttribute(writer, "xmlns:text", "urn:oasis:names:tc:opendocument:xmlns:text:1.0")
        libxml2.xmlTextWriterWriteAttribute(writer, "xmlns:table", "urn:oasis:names:tc:opendocument:xmlns:table:1.0")
        libxml2.xmlTextWriterWriteAttribute(writer, "xmlns:calcext", "urn:org:documentfoundation:names:experimental:calc:xmlns:calcext:1.0")
        libxml2.xmlTextWriterWriteAttribute(writer, "xmlns:style", "urn:oasis:names:tc:opendocument:xmlns:style:1.0")
        libxml2.xmlTextWriterWriteAttribute(writer, "office:version", "1.2")

        libxml2.xmlTextWriterStartElement(writer, "office:automatic-styles")

        libxml2.xmlTextWriterStartElement(writer, "style:style")
        libxml2.xmlTextWriterWriteAttribute(writer, "style:name", "COL_DATE")
        libxml2.xmlTextWriterWriteAttribute(writer, "style:family", "table-column")
        libxml2.xmlTextWriterStartElement(writer, "style:table-column-properties")
        libxml2.xmlTextWriterWriteAttribute(writer, "style:column-width", "100.00pt")
        libxml2.xmlTextWriterEndElement(writer)
        libxml2.xmlTextWriterEndElement(writer)

        libxml2.xmlTextWriterStartElement(writer, "style:style")
        libxml2.xmlTextWriterWriteAttribute(writer, "style:name", "COL_SCR")
        libxml2.xmlTextWriterWriteAttribute(writer, "style:family", "table-column")
        libxml2.xmlTextWriterStartElement(writer, "style:table-column-properties")
        libxml2.xmlTextWriterWriteAttribute(writer, "style:column-width", "200.00pt")
        libxml2.xmlTextWriterEndElement(writer)
        libxml2.xmlTextWriterEndElement(writer)

        libxml2.xmlTextWriterStartElement(writer, "style:style")
        libxml2.xmlTextWriterWriteAttribute(writer, "style:name", "CELL_DATE")
        libxml2.xmlTextWriterWriteAttribute(writer, "style:family", "table-cell")
        libxml2.xmlTextWriterWriteAttribute(writer, "style:data-style-name", "NUMFMT_DATE")
        libxml2.xmlTextWriterEndElement(writer)

        libxml2.xmlTextWriterEndElement(writer)

        libxml2.xmlTextWriterStartElement(writer, "office:body")
        libxml2.xmlTextWriterStartElement(writer, "office:spreadsheet")

        libxml2.xmlTextWriterStartElement(writer, "table:calculation-settings")
        libxml2.xmlTextWriterWriteAttribute(writer, "table:use-regular-expressions", "false")
        libxml2.xmlTextWriterEndElement(writer)

        for session in self.selectedSessions {
            libxml2.xmlTextWriterStartElement(writer, "table:table")
            libxml2.xmlTextWriterWriteAttribute(writer, "table:name", "\(session.name!)")

            libxml2.xmlTextWriterStartElement(writer, "table:table-column")
            libxml2.xmlTextWriterWriteAttribute(writer, "table:number-columns-repeated", "3")
            libxml2.xmlTextWriterEndElement(writer)

            libxml2.xmlTextWriterStartElement(writer, "table:table-column")
            libxml2.xmlTextWriterWriteAttribute(writer, "table:style-name", "COL_SCR")
            libxml2.xmlTextWriterEndElement(writer)

            libxml2.xmlTextWriterStartElement(writer, "table:table-column")
            libxml2.xmlTextWriterWriteAttribute(writer, "table:style-name", "COL_DATE")
            libxml2.xmlTextWriterEndElement(writer)

            for solve in session.solves?.allObjects as! [Solve] {
                libxml2.xmlTextWriterStartElement(writer, "table:table-row")

                let t = numberFormatter.string(from: NSNumber(value: solve.time))!

                writeCell(writer: writer, content: t, type: "float")
                writeCell(writer: writer, content: Penalty(rawValue: solve.penalty)!.exportName())
                writeCell(writer: writer, content: solve.comment)
                writeCell(writer: writer, content: solve.scramble!)
                writeCell(writer: writer, date: solve.date!)

                libxml2.xmlTextWriterEndElement(writer)
            }

            libxml2.xmlTextWriterEndElement(writer)
        }
        libxml2.xmlTextWriterEndElement(writer)
        libxml2.xmlTextWriterEndElement(writer)
        libxml2.xmlTextWriterEndElement(writer)
        libxml2.xmlTextWriterEndDocument(writer)

        let content = Data(bytes: buf.pointee.content, count: Int(buf.pointee.use))
        libxml2.xmlFreeTextWriter(writer)
        libxml2.xmlBufferFree(buf)

        try archive.addEntry(with: "content.xml", data: content)
        try archive.addEntry(with: "styles.xml", data: styles)
        try archive.addEntry(with: "META-INF/manifest.xml", data: metaInf)

        let wrapper = FileWrapper(regularFileWithContents: archive.data!)
        wrapper.preferredFilename = "CubeTime Export.ods"
        return wrapper
    }
}

class CSTimerExportFormat: ExportFormat {
    override func getName() -> String {
        return String(localized: "JSON (csTimer)")
    }

    static var _readableContentTypes: [UTType] = [.json]

    override func fileWrapper(snapshot: Set<Session>, configuration: WriteConfiguration) throws -> FileWrapper {
        var exportData: [String: Any] = [:]
        var properties: [String: Any] = [:]
        var sessionData: [String: [String: Any]] = [:]

        for (idx, session) in self.selectedSessions.enumerated() {
            let sortedSolves = (session.solves?.allObjects as? [Solve] ?? []).sorted {
                ($0.date ?? .distantPast) < ($1.date ?? .distantPast)
            }
            let solvesCSTimer = sortedSolves.map { solve in
                let pen = switch Penalty(rawValue: solve.penalty)! {
                case .none: 0
                case .dnf: -1
                case .plustwo: 2000
                }
                let time = Int(solve.time * 1000.0)
                return [[pen, time], solve.scramble ?? "", solve.comment ?? "", Int(solve.date!.timeIntervalSince1970)] as [any Encodable]
            }

            exportData["session\(idx+1)"] = solvesCSTimer

            sessionData["\(idx+1)"] = [
                "name": "CubeTime Export - \(session.name ?? "")",
                "scrType": PUZZLE_TYPES[Int(session.scrambleType)].cstimerName
            ]
        }

        let sessionDataJson = try jsonSerialize(obj: sessionData)
        properties["sessionData"] = String(data: sessionDataJson, encoding: .utf8)
        exportData["properties"] = properties

        let exportDataJson = try jsonSerialize(obj: exportData)

        let wrapper = FileWrapper(regularFileWithContents: exportDataJson)
        wrapper.preferredFilename = "CubeTime Export (csTimer).json"
        return wrapper
    }
}

class CubeTimeJSONExportFormat: ExportFormat {
    override func getName() -> String {
        return String(localized: "JSON (CubeTime Stats & Backup)")
    }

    static var _readableContentTypes: [UTType] = [.json]

    override func fileWrapper(snapshot: Set<Session>, configuration: WriteConfiguration) throws -> FileWrapper {
        let data = try StatsExportHelper.buildCubeTimeJSON(sessions: Array(self.selectedSessions))
        let wrapper = FileWrapper(regularFileWithContents: data)
        wrapper.preferredFilename = "CubeTime Export (Stats).json"
        return wrapper
    }
}

// MARK: - Stats Export Helpers & Documents

enum StatsExportHelper {
    static func computeStatistics(for solves: [Solve]) -> [String: Any] {
        let sortedByDate = solves.sorted { ($0.date ?? .distantPast) < ($1.date ?? .distantPast) }
        let validSolves = sortedByDate.filter { $0.penalty != Penalty.dnf.rawValue }
        let solveCount = sortedByDate.count

        var stats: [String: Any] = [
            "solveCount": solveCount,
            "dnfCount": solveCount - validSolves.count
        ]

        if !validSolves.isEmpty {
            let mean = validSolves.reduce(0.0) { $0 + $1.timeIncPen } / Double(validSolves.count)
            stats["sessionMean"] = mean
            if let best = validSolves.min(by: { $0.timeIncPen < $1.timeIncPen }) {
                stats["bestSingle"] = [
                    "time": best.time,
                    "penalty": best.penalty,
                    "formatted": formatSolveTime(secs: best.time, penalty: Penalty(rawValue: best.penalty) ?? .none)
                ]
            }
        }

        func averageDict(for size: Int) -> [String: Any]? {
            guard sortedByDate.count >= size else { return nil }
            let recent = Array(sortedByDate.suffix(size))
            let current = StopwatchManager.getCalculatedAverage(forSolves: recent, name: "Ao\(size)", isCompsim: false)

            var bestAvg: CalculatedAverage?
            if sortedByDate.count == size {
                bestAvg = current
            } else {
                for start in 0...(sortedByDate.count - size) {
                    let window = Array(sortedByDate[start..<(start + size)])
                    if let avg = StopwatchManager.getCalculatedAverage(forSolves: window, name: "Ao\(size)", isCompsim: false) {
                        if let existing = bestAvg {
                            if avg < existing { bestAvg = avg }
                        } else {
                            bestAvg = avg
                        }
                    }
                }
            }

            var result: [String: Any] = [:]
            if let cur = current, let val = cur.average {
                result["current"] = formatSolveTime(secs: val, penalty: cur.totalPen)
                result["currentSeconds"] = cur.totalPen == .dnf ? -1.0 : val
            }
            if let best = bestAvg, let val = best.average {
                result["best"] = formatSolveTime(secs: val, penalty: best.totalPen)
                result["bestSeconds"] = best.totalPen == .dnf ? -1.0 : val
            }
            return result.isEmpty ? nil : result
        }

        if let ao5 = averageDict(for: 5) { stats["ao5"] = ao5 }
        if let ao12 = averageDict(for: 12) { stats["ao12"] = ao12 }
        if let ao100 = averageDict(for: 100) { stats["ao100"] = ao100 }

        return stats
    }

    static func buildCubeTimeJSON(sessions: [Session]) throws -> Data {
        let isoFormatter = ISO8601DateFormatter()
        var sessionPayloads: [[String: Any]] = []

        for session in sessions {
            let solves = (session.solves?.allObjects as? [Solve] ?? []).sorted {
                ($0.date ?? .distantPast) < ($1.date ?? .distantPast)
            }

            let solvePayloads: [[String: Any]] = solves.map { solve in
                var dict: [String: Any] = [
                    "time": solve.time,
                    "penalty": solve.penalty,
                    "scramble": solve.scramble ?? "",
                    "scrambleType": solve.scrambleType,
                    "date": isoFormatter.string(from: solve.date ?? Date())
                ]
                if let comment = solve.comment, !comment.isEmpty {
                    dict["comment"] = comment
                }
                if let multiSolve = solve as? MultiphaseSolve, let phases = multiSolve.phases {
                    dict["phases"] = phases
                }
                return dict
            }

            var sessionDict: [String: Any] = [
                "name": session.name ?? "Session",
                "sessionType": session.sessionType,
                "scrambleType": session.scrambleType,
                "pinned": session.pinned,
                "statistics": computeStatistics(for: solves),
                "solves": solvePayloads
            ]

            if let compSim = session as? CompSimSession {
                sessionDict["target"] = compSim.target
            }
            if let multi = session as? MultiphaseSession {
                sessionDict["phaseCount"] = multi.phaseCount
            }

            sessionPayloads.append(sessionDict)
        }

        let root: [String: Any] = [
            "app": "CubeTime",
            "formatVersion": 1,
            "exportedAt": isoFormatter.string(from: Date()),
            "sessions": sessionPayloads
        ]

        return try JSONSerialization.data(withJSONObject: root, options: [.prettyPrinted, .sortedKeys])
    }

    static func buildTextSummary(session: Session, stopwatchManager: StopwatchManager) -> String {
        let sessionName = session.name ?? "Session"
        let puzzleName = PUZZLE_TYPES[safe: Int(session.scrambleType)]?.name ?? "3x3"
        var lines: [String] = [
            "CubeTime Statistics — \(sessionName) (\(puzzleName))",
            "Solves: \(stopwatchManager.getNumberOfSolves())"
        ]
        if let mean = stopwatchManager.sessionMean {
            lines.append("Session Mean: \(formatSolveTime(secs: mean))")
        }
        if let best = stopwatchManager.bestSingle {
            lines.append("Best Single: \(formatSolveTime(secs: best.time, penalty: Penalty(rawValue: best.penalty) ?? .none))")
        }
        if let curAo5 = stopwatchManager.currentAo5, let val = curAo5.average {
            lines.append("Current Ao5: \(formatSolveTime(secs: val, penalty: curAo5.totalPen))")
        }
        if let bestAo5 = stopwatchManager.bestAo5, let val = bestAo5.average {
            lines.append("Best Ao5: \(formatSolveTime(secs: val, penalty: bestAo5.totalPen))")
        }
        if let curAo12 = stopwatchManager.currentAo12, let val = curAo12.average {
            lines.append("Current Ao12: \(formatSolveTime(secs: val, penalty: curAo12.totalPen))")
        }
        if let bestAo12 = stopwatchManager.bestAo12, let val = bestAo12.average {
            lines.append("Best Ao12: \(formatSolveTime(secs: val, penalty: bestAo12.totalPen))")
        }
        if let curAo100 = stopwatchManager.currentAo100, let val = curAo100.average {
            lines.append("Current Ao100: \(formatSolveTime(secs: val, penalty: curAo100.totalPen))")
        }
        if let bestAo100 = stopwatchManager.bestAo100, let val = bestAo100.average {
            lines.append("Best Ao100: \(formatSolveTime(secs: val, penalty: bestAo100.totalPen))")
        }
        return lines.joined(separator: "\n")
    }
}

struct SessionStatsDocument: FileDocument {
    static var readableContentTypes: [UTType] = [.json, .commaSeparatedText]

    var data: Data

    init(data: Data) {
        self.data = data
    }

    init(configuration: ReadConfiguration) throws {
        self.data = configuration.file.regularFileContents ?? Data()
    }

    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper {
        return FileWrapper(regularFileWithContents: data)
    }
}

// MARK: - Export & Import ViewModel

class ExportViewModel: ObservableObject {
    let allFormats: [ExportFormat] = [
        CubeTimeJSONExportFormat(),
        CSTimerExportFormat(),
        CSVExportFormat(),
        ODSExportFormat()
    ]

    @Published var exportFlowState: ExportFlowState = .pickingSessions
    @Published var selectedSessions = Set<Session>()
    @Published var selectedFormats: [ExportFormat] = []

    @Published var importFlowState: ImportFlowState = .pickingFile
    @Published var importedSessions: [ImportedSessionItem] = []
    @Published var importErrorMessage: String?

    @Published var showImport = false
    @Published var showExport = false

    private var cancellables: Set<AnyCancellable> = []

    init() {
        $selectedSessions
            .sink(receiveValue: { newValue in
                for format in self.allFormats {
                    format.selectedSessions = newValue
                }
            })
            .store(in: &cancellables)
    }

    func finishExport(result: Result<[URL], Error>) {
        self.exportFlowState = .finished(result)
        self.selectedFormats.removeAll()
        self.selectedSessions.removeAll()
    }

    func resetImport() {
        self.importFlowState = .pickingFile
        self.importedSessions = []
        self.importErrorMessage = nil
    }

    func handleImportFile(url: URL) {
        let accessed = url.startAccessingSecurityScopedResource()
        defer {
            if accessed { url.stopAccessingSecurityScopedResource() }
        }

        do {
            let data = try Data(contentsOf: url)
            let parsed = try Self.parseImportData(data: data, filename: url.deletingPathExtension().lastPathComponent)
            if parsed.isEmpty {
                self.importErrorMessage = ImportError.noSessionsFound.localizedDescription
                self.importFlowState = .finished(.failure(ImportError.noSessionsFound))
            } else {
                self.importedSessions = parsed
                self.importErrorMessage = nil
                self.importFlowState = .pickingSessions
            }
        } catch {
            self.importErrorMessage = error.localizedDescription
            self.importFlowState = .finished(.failure(error))
        }
    }

    func confirmImport(into context: NSManagedObjectContext, stopwatchManager: StopwatchManager) {
        let selected = importedSessions.filter { $0.isSelected }
        guard !selected.isEmpty else { return }

        var totalSolvesImported = 0
        var lastCreatedSession: Session?

        for item in selected {
            let session: Session
            switch item.sessionType {
            case .compsim:
                let comp = CompSimSession(context: context)
                comp.target = item.target ?? 0
                session = comp
            case .multiphase:
                let multi = MultiphaseSession(context: context)
                multi.phaseCount = item.phaseCount ?? 2
                session = multi
            default:
                session = Session(context: context)
            }

            session.name = item.name.isEmpty ? "Imported Session" : item.name
            session.sessionType = item.sessionType.rawValue
            session.scrambleType = item.scrambleType
            session.pinned = item.pinned
            session.lastUsed = Date()

            for solveItem in item.solves {
                let solve: Solve
                if item.sessionType == .multiphase, let phases = solveItem.phases {
                    let mSolve = MultiphaseSolve(context: context)
                    mSolve.phases = phases
                    solve = mSolve
                } else {
                    solve = Solve(context: context)
                }
                solve.time = solveItem.time
                solve.penalty = solveItem.penalty.rawValue
                solve.comment = solveItem.comment
                solve.scramble = solveItem.scramble
                solve.scrambleType = solveItem.scrambleType ?? item.scrambleType
                solve.date = solveItem.date
                solve.session = session
                totalSolvesImported += 1
            }

            lastCreatedSession = session
        }

        do {
            try context.save()
            if let last = lastCreatedSession {
                stopwatchManager.currentSession = last
            } else {
                stopwatchManager.statsGetFromCache()
            }
            self.importFlowState = .finished(.success(totalSolvesImported))
        } catch {
            self.importFlowState = .finished(.failure(error))
        }
    }

    // MARK: - Parsers

    static func parseImportData(data: Data, filename: String) throws -> [ImportedSessionItem] {
        if let jsonObj = try? JSONSerialization.jsonObject(with: data, options: []) as? [String: Any] {
            if let sessionsArray = jsonObj["sessions"] as? [[String: Any]] {
                return parseCubeTimeJSON(sessionsArray: sessionsArray)
            }
            if jsonObj.keys.contains(where: { $0.hasPrefix("session") }) {
                return parseCSTimerJSON(root: jsonObj)
            }
        }

        if let text = String(data: data, encoding: .utf8) {
            let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
            if !trimmed.isEmpty {
                return parseCSV(text: trimmed, defaultName: filename)
            }
        }

        throw ImportError.unsupportedFormat
    }

    private static func parseCubeTimeJSON(sessionsArray: [[String: Any]]) -> [ImportedSessionItem] {
        let isoFormatter = ISO8601DateFormatter()
        var results: [ImportedSessionItem] = []

        for dict in sessionsArray {
            let name = dict["name"] as? String ?? "Imported Session"
            let rawType = Int16(dict["sessionType"] as? Int ?? 0)
            let sessionType = SessionType(rawValue: rawType) ?? .standard
            let scrambleType = Int32(dict["scrambleType"] as? Int ?? 1)
            let pinned = dict["pinned"] as? Bool ?? false
            let target = dict["target"] as? Double
            let phaseCount = (dict["phaseCount"] as? Int).map { Int16($0) }
            let solvesRaw = dict["solves"] as? [[String: Any]] ?? []

            var solves: [ImportedSolveItem] = []
            for s in solvesRaw {
                guard let time = s["time"] as? Double else { continue }
                let penRaw = Int16(s["penalty"] as? Int ?? 0)
                let penalty = Penalty(rawValue: penRaw) ?? .none
                let comment = s["comment"] as? String
                let scramble = s["scramble"] as? String ?? ""
                let sType = (s["scrambleType"] as? Int).map { Int32($0) }
                let dateStr = s["date"] as? String
                let date = dateStr.flatMap { isoFormatter.date(from: $0) } ?? Date()
                let phases = s["phases"] as? [Double]

                solves.append(ImportedSolveItem(
                    time: time,
                    penalty: penalty,
                    comment: comment,
                    scramble: scramble,
                    scrambleType: sType,
                    date: date,
                    phases: phases
                ))
            }

            results.append(ImportedSessionItem(
                name: name,
                sessionType: sessionType,
                scrambleType: scrambleType,
                pinned: pinned,
                target: target,
                phaseCount: phaseCount,
                solves: solves,
                sourceFormat: .cubetimeJSON
            ))
        }

        return results
    }

    private static func parseCSTimerJSON(root: [String: Any]) -> [ImportedSessionItem] {
        var sessionMeta: [String: [String: Any]] = [:]
        if let props = root["properties"] as? [String: Any],
           let sessionDataStr = props["sessionData"] as? String,
           let sessionDataBytes = sessionDataStr.data(using: .utf8),
           let parsedMeta = try? JSONSerialization.jsonObject(with: sessionDataBytes, options: []) as? [String: [String: Any]] {
            sessionMeta = parsedMeta
        }

        let sessionKeys = root.keys
            .filter { $0.hasPrefix("session") }
            .sorted {
                let n1 = Int($0.replacingOccurrences(of: "session", with: "")) ?? 0
                let n2 = Int($1.replacingOccurrences(of: "session", with: "")) ?? 0
                return n1 < n2
            }

        var results: [ImportedSessionItem] = []

        for key in sessionKeys {
            guard let rawSolves = root[key] as? [[Any]], !rawSolves.isEmpty else { continue }
            let idxStr = key.replacingOccurrences(of: "session", with: "")
            let meta = sessionMeta[idxStr]
            let rawName = (meta?["name"] as? String) ?? "csTimer \(idxStr)"
            let cleanName = rawName.replacingOccurrences(of: "CubeTime Export - ", with: "")
            let scrTypeStr = meta?["scrType"] as? String ?? "333"
            let scrambleType = Int32(PUZZLE_TYPES.firstIndex(where: { $0.cstimerName == scrTypeStr }) ?? 1)

            var solves: [ImportedSolveItem] = []
            for entry in rawSolves {
                guard entry.count >= 2,
                      let timeArr = entry[0] as? [Any],
                      timeArr.count >= 2 else { continue }

                let penCode = (timeArr[0] as? Int) ?? 0
                let ms = (timeArr[1] as? Double) ?? Double(timeArr[1] as? Int ?? 0)
                let penalty: Penalty = switch penCode {
                case -1: .dnf
                case 2000: .plustwo
                default: .none
                }

                let scramble = entry[1] as? String ?? ""
                let comment = entry.count >= 3 ? (entry[2] as? String) : nil
                let timestamp = entry.count >= 4 ? ((entry[3] as? Double) ?? Double(entry[3] as? Int ?? 0)) : 0
                let date = timestamp > 0 ? Date(timeIntervalSince1970: timestamp) : Date()

                solves.append(ImportedSolveItem(
                    time: ms / 1000.0,
                    penalty: penalty,
                    comment: (comment?.isEmpty == true) ? nil : comment,
                    scramble: scramble,
                    scrambleType: scrambleType,
                    date: date,
                    phases: nil
                ))
            }

            if !solves.isEmpty {
                results.append(ImportedSessionItem(
                    name: cleanName,
                    sessionType: .standard,
                    scrambleType: scrambleType,
                    pinned: false,
                    target: nil,
                    phaseCount: nil,
                    solves: solves,
                    sourceFormat: .csTimerJSON
                ))
            }
        }

        return results
    }

    private static func parseCSV(text: String, defaultName: String) -> [ImportedSessionItem] {
        let lines = text.components(separatedBy: .newlines).filter { !$0.trimmingCharacters(in: .whitespaces).isEmpty }
        guard !lines.isEmpty else { return [] }

        let headerCols = splitCSVLine(lines[0]).map { $0.lowercased().trimmingCharacters(in: .whitespaces) }
        let hasHeader = headerCols.contains("time") || headerCols.contains("scramble")
        let startIndex = hasHeader ? 1 : 0
        let hasPenaltyCol = headerCols.contains("penalty")

        let isoFormatter = ISO8601DateFormatter()
        var solves: [ImportedSolveItem] = []

        for i in startIndex..<lines.count {
            let cols = splitCSVLine(lines[i])
            guard !cols.isEmpty else { continue }

            let rawTimeStr = cols[0].trimmingCharacters(in: .whitespaces)
            var penalty: Penalty = .none
            var timeVal: Double?

            if rawTimeStr.uppercased() == "DNF" {
                penalty = .dnf
                timeVal = 0
            } else if rawTimeStr.hasSuffix("+") {
                penalty = .plustwo
                let cleaned = String(rawTimeStr.dropLast())
                timeVal = Double(cleaned) ?? timeFromStr(cleaned)
                if let t = timeVal { timeVal = max(0, t - 2.0) }
            } else {
                timeVal = Double(rawTimeStr) ?? timeFromStr(rawTimeStr)
            }

            guard let finalTime = timeVal else { continue }

            var comment: String?
            var scramble = ""
            var date = Date()

            if hasPenaltyCol {
                let penStr = cols[safe: 1]?.trimmingCharacters(in: .whitespaces).lowercased() ?? ""
                if penStr == "dnf" { penalty = .dnf }
                else if penStr == "plustwo" || penStr == "+2" { penalty = .plustwo }
                comment = cols[safe: 2]
                scramble = cols[safe: 3] ?? ""
                if let dateStr = cols[safe: 4] {
                    date = isoFormatter.date(from: dateStr) ?? Date()
                }
            } else {
                comment = cols[safe: 1]
                scramble = cols[safe: 2] ?? ""
                if let dateStr = cols[safe: 3] {
                    date = isoFormatter.date(from: dateStr) ?? Date()
                }
            }

            solves.append(ImportedSolveItem(
                time: finalTime,
                penalty: penalty,
                comment: (comment?.isEmpty == true) ? nil : comment,
                scramble: scramble,
                scrambleType: nil,
                date: date,
                phases: nil
            ))
        }

        guard !solves.isEmpty else { return [] }

        return [ImportedSessionItem(
            name: defaultName.isEmpty ? "Imported CSV" : defaultName,
            sessionType: .standard,
            scrambleType: 1,
            pinned: false,
            target: nil,
            phaseCount: nil,
            solves: solves,
            sourceFormat: .csv
        )]
    }

    private static func splitCSVLine(_ line: String) -> [String] {
        var result: [String] = []
        var current = ""
        var inQuotes = false
        var iterator = line.makeIterator()

        while let char = iterator.next() {
            if char == "\"" {
                inQuotes.toggle()
            } else if char == "," && !inQuotes {
                result.append(current)
                current = ""
            } else {
                current.append(char)
            }
        }
        result.append(current)
        return result
    }
}
