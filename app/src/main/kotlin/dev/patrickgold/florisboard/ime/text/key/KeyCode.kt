/*
 * Copyright (C) 2021-2025 The FlorisBoard Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package dev.patrickgold.florisboard.ime.text.key

object KeyCode {
    object Spec {
        const val CHARACTERS_MIN = 1
        const val CHARACTERS_MAX = 65535
        val CHARACTERS = CHARACTERS_MIN..CHARACTERS_MAX

        const val INTERNAL_MIN = -9999
        const val INTERNAL_MAX = -1
        val INTERNAL = INTERNAL_MIN..INTERNAL_MAX
    }

    const val UNSPECIFIED =                    0

    const val PHONE_WAIT =                    59 // ;
    const val PHONE_PAUSE =                   44 // ,

    const val SPACE =                         32
    const val ESCAPE =                        27
    const val ENTER =                         10
    const val TAB =                            9

    const val CTRL =                          -1
    const val CTRL_LOCK =                     -2
    const val ALT =                           -3
    const val ALT_LOCK =                      -4
    const val FN =                            -5
    const val FN_LOCK =                       -6
    const val DELETE =                        -7
    const val DELETE_WORD =                   -8
    const val FORWARD_DELETE =                -9
    const val FORWARD_DELETE_WORD =          -10
    const val SHIFT =                        -11
    const val CAPS_LOCK =                    -13
    // Enter sent as a key press in every field, offered on a long press of Enter (see
    // EditorInstance.performEnterKeyPress). -14 was free between the modifiers and the arrows.
    const val ENTER_KEY_PRESS =              -14

    const val ARROW_LEFT =                   -21
    const val ARROW_RIGHT =                  -22
    const val ARROW_UP =                     -23
    const val ARROW_DOWN =                   -24
    const val MOVE_START_OF_PAGE =           -25
    const val MOVE_END_OF_PAGE =             -26
    const val MOVE_START_OF_LINE =           -27
    const val MOVE_END_OF_LINE =             -28

    const val CLIPBOARD_COPY =               -31
    const val CLIPBOARD_CUT =                -32
    const val CLIPBOARD_PASTE =              -33
    const val CLIPBOARD_SELECT =             -34
    const val CLIPBOARD_SELECT_ALL =         -35
    const val CLIPBOARD_CLEAR_HISTORY =      -36
    const val CLIPBOARD_CLEAR_FULL_HISTORY = -37
    const val CLIPBOARD_CLEAR_PRIMARY_CLIP = -38

    const val TOGGLE_FLOATING_WINDOW =      -109
    const val TOGGLE_COMPACT_LAYOUT =       -110
    const val COMPACT_LAYOUT_TO_LEFT =      -111
    const val COMPACT_LAYOUT_TO_RIGHT =     -112
    const val SPLIT_LAYOUT =                -113
    const val MERGE_LAYOUT =                -114
    const val TOGGLE_RESIZE_MODE =          -115
    const val TOGGLE_NUMBER_ROW =           -116

    const val UNDO =                        -131
    const val REDO =                        -132

    const val VIEW_CHARACTERS =             -201
    const val VIEW_SYMBOLS =                -202
    const val VIEW_SYMBOLS2 =               -203
    const val VIEW_NUMERIC =                -204
    const val VIEW_NUMERIC_ADVANCED =       -205
    const val VIEW_PHONE =                  -206
    const val VIEW_PHONE2 =                 -207

    const val IME_UI_MODE_TEXT =            -211
    const val IME_UI_MODE_MEDIA =           -212
    const val IME_UI_MODE_CLIPBOARD =       -213
    const val IME_UI_MODE_DICTATE =         -214

    // Dictate: record a spoken instruction and send it straight to the rewording model (live prompt).
    const val DICTATE_LIVE_PROMPT =         -215
    // Dictate: open the AI prompt panel (always-available list of rewording prompts).
    const val DICTATE_PROMPTS =             -216
    // Dictate: re-insert the last successful dictation (safety net after a field clear, e.g. rotation).
    const val DICTATE_REINSERT =            -217
    // Opens the GIF search panel (KLIPY).
    const val IME_UI_MODE_GIF =             -218
    // Opens the local sticker panel (a folder the user picked, issue #280).
    const val IME_UI_MODE_STICKER =         -219
    // Opens the text editing panel: cursor pad, select toggle, clipboard actions (issue #386).
    const val IME_UI_MODE_EDITING =         -220

    const val SYSTEM_INPUT_METHOD_PICKER =  -221
    const val SYSTEM_PREV_INPUT_METHOD =    -222
    const val SYSTEM_NEXT_INPUT_METHOD =    -223
    const val IME_SUBTYPE_PICKER =          -224
    const val IME_PREV_SUBTYPE =            -225
    const val IME_NEXT_SUBTYPE =            -226
    const val LANGUAGE_SWITCH =             -227
    const val SHOW_SUBTYPE_PICKER =         -228

    // Opens the scan panel: photograph printed text and tap the part of it to insert (issue #390).
    // Out of the -211…-220 run of panel openers because that run is full; -229 and -230 were the two
    // free numbers left in this block. Not -245, which is in QuickActionArrangement.REMOVED_ACTION_CODES
    // and would be stripped out of every stored arrangement.
    const val IME_UI_MODE_SCAN =            -229
    // Opens or closes the on-device translate bar (issue #424). -230 is the last free number of this block,
    // see IME_UI_MODE_SCAN above.
    const val TRANSLATE =                   -230

    const val IME_SHOW_UI =                 -231
    const val IME_HIDE_UI =                 -232
    // Dictate: opens the transcription provider picker over the keyboard (issue #431). -233 is the first
    // free number after the -211…-230 block, which is full.
    const val DICTATE_SWITCH_PROVIDER =     -233
    // Dictate: from the typing keyboard back to the classic dictation layout, in the mode that has both.
    const val DICTATE_CLASSIC_LAYOUT =      -234

    const val TOGGLE_SMARTBAR_VISIBILITY =  -241
    const val TOGGLE_ACTIONS_OVERFLOW =     -242
    const val TOGGLE_ACTIONS_EDITOR =       -243
    const val TOGGLE_INCOGNITO_MODE =       -244

    const val URI_COMPONENT_TLD =           -255

    const val SETTINGS =                    -301

    const val CURRENCY_SLOT_1 =             -801
    const val CURRENCY_SLOT_2 =             -802
    const val CURRENCY_SLOT_3 =             -803
    const val CURRENCY_SLOT_4 =             -804
    const val CURRENCY_SLOT_5 =             -805
    const val CURRENCY_SLOT_6 =             -806

    const val MULTIPLE_CODE_POINTS =        -902
    /**
     * A key whose label previews text that is already in the editor, so pressing it must write nothing
     * (issue #315: the अ key wearing the pending consonant). Distinct from [NOOP], which draws a cross
     * over the label to say "this key is dead".
     */
    const val PREVIEW_ONLY =                -903
    const val DRAG_MARKER =                 -991
    const val NOOP =                        -999

    const val CHAR_WIDTH_SWITCHER =        -9701
    const val CHAR_WIDTH_FULL =            -9702
    const val CHAR_WIDTH_HALF =            -9703

    const val KANA_SMALL =                 12307
    const val KANA_SWITCHER =              -9710
    const val KANA_HIRA =                  -9711
    const val KANA_KATA =                  -9712
    const val KANA_HALF_KATA =             -9713

    const val KESHIDA =                     1600
    const val HALF_SPACE =                  8204

    const val CJK_SPACE =                  12288
}
