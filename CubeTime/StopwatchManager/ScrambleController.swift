import Foundation
import SwiftUI

class ScrambleController: ObservableObject {    
    @Published var scrambleType: Int32 {
        didSet {
            rescramble()
        }
    }
    
    var scrambleWorkItem: DispatchWorkItem?
    var prevScrambleStr: String! = nil
    
    let onSetScrambleStr: ((_ newScr: String?) -> ())?
    
    @Published var scrambleSVG: String? = nil
    @Published var scrambleStr: String? = nil {
        didSet {
            onSetScrambleStr?(scrambleStr)
        }
    }
    
    init(scrambleType: Int32 = 1, onSetScrambleStr: ((_ newScr: String?) -> ())? = nil) {
        self.scrambleType = scrambleType
        self.onSetScrambleStr = onSetScrambleStr
    }
    
    func safeGetScramble() -> String {
        var isolate: OpaquePointer? = nil
        var thread: OpaquePointer? = nil

        guard graal_create_isolate(nil, &isolate, &thread) == 0, let thread else {
            return ""
        }
        defer { graal_tear_down_isolate(thread) }

        if let cStr = tnoodle_lib_scramble(thread, scrambleType) {
            return String(cString: cStr)
        }
        return ""
    }
    
    
    func rescramble() {
        #if DEBUG
        NSLog("Rescramble called")
        #endif
        
        prevScrambleStr = scrambleStr
        scrambleStr = nil
        scrambleSVG = nil
        let newWorkItem = DispatchWorkItem {
            let scrTypeAtWorkStart = self.scrambleType
            let scramble = self.safeGetScramble()

            if scrTypeAtWorkStart == self.scrambleType {
                DispatchQueue.main.async {
                    self.scrambleStr = scramble
                }
                
                var isolate: OpaquePointer? = nil
                var thread: OpaquePointer? = nil
                
                
                
                var svg: String? = nil
                if graal_create_isolate(nil, &isolate, &thread) == 0, let thread {
                    scramble.withCString { s in
                        if let cSvg = tnoodle_lib_draw_scramble(thread, scrTypeAtWorkStart, s) {
                            svg = String(cString: cSvg)
                        }
                    }
                    graal_tear_down_isolate(thread)
                }
                
            
                DispatchQueue.main.async {
                    self.scrambleSVG = svg
                }
            } else {
                self.scrambleWorkItem?.cancel()
            }
        }
        scrambleWorkItem = newWorkItem
        DispatchQueue.global(qos: .userInitiated).async(execute: newWorkItem)
    }
}
