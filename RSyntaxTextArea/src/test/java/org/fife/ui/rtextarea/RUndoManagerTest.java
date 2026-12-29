/*
 * This library is distributed under a modified BSD license.  See the included
 * LICENSE file for details.
 */
package org.fife.ui.rtextarea;

import javax.swing.event.UndoableEditEvent;
import javax.swing.event.UndoableEditListener;
import javax.swing.text.AbstractDocument;
import javax.swing.text.BadLocationException;
import javax.swing.undo.AbstractUndoableEdit;

import org.fife.ui.SwingRunnerExtension;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;


/**
 * Unit tests for the {@link RUndoManager} class.
 *
 * @author Robert Futrell
 * @version 1.0
 */
@ExtendWith(SwingRunnerExtension.class)
class RUndoManagerTest {


	/**
	 * Simulates the user typing {@code str} one character at a time at the
	 * end of {@code textArea}, since {@code append()} does not necessarily
	 * move the caret the way real key presses would.
	 */
	private static void type(RTextArea textArea, String str) throws BadLocationException {
		for (int i = 0; i < str.length(); i++) {
			int end = textArea.getDocument().getLength();
			textArea.getDocument().insertString(end, String.valueOf(str.charAt(i)), null);
			textArea.setCaretPosition(end + 1);
		}
	}


	@Test
	void testUndoableEditHappened_newLineStartsNewCompoundEdit() throws BadLocationException {

		RTextArea textArea = new RTextArea();

		type(textArea, "foo");
		type(textArea, "\n");
		type(textArea, "bar");

		Assertions.assertEquals("foo\nbar", textArea.getText());

		// "bar" is undone as its own edit.
		textArea.undoLastAction();
		Assertions.assertEquals("foo\n", textArea.getText());

		// The newline is undone separately from the text before or after it.
		textArea.undoLastAction();
		Assertions.assertEquals("foo", textArea.getText());

		// "foo" is undone as its own edit.
		textArea.undoLastAction();
		Assertions.assertEquals("", textArea.getText());

		Assertions.assertFalse(textArea.canUndo());
	}


	/**
	 * Simulates pasting {@code str} at the end of {@code textArea} as a
	 * single edit, the way {@code JTextComponent.paste()} would, rather
	 * than one character at a time like {@link #type(RTextArea, String)}.
	 */
	private static void paste(RTextArea textArea, String str) throws BadLocationException {
		int end = textArea.getDocument().getLength();
		textArea.getDocument().insertString(end, str, null);
		textArea.setCaretPosition(end + str.length());
	}


	@Test
	void testUndoableEditHappened_pastedTextWithNewlineIsUndoneAsOneEdit() throws BadLocationException {

		RTextArea textArea = new RTextArea();

		type(textArea, "foo");
		paste(textArea, "one\ntwo");

		Assertions.assertEquals("fooone\ntwo", textArea.getText());

		// The entire pasted blob, newline included, is undone as one edit.
		textArea.undoLastAction();
		Assertions.assertEquals("foo", textArea.getText());

		// "foo" is undone as its own edit.
		textArea.undoLastAction();
		Assertions.assertEquals("", textArea.getText());

		Assertions.assertFalse(textArea.canUndo());
	}


	@Test
	void testUndoableEditHappened_atomicNewLineStartsNewCompoundEdit() throws BadLocationException {

		RTextArea textArea = new RTextArea();

		type(textArea, "foo");

		// Simulates a newline insertion wrapped in an atomic edit, the way
		// RSyntaxTextAreaEditorKit.InsertBreakAction wraps a newline plus
		// auto-indent whitespace in beginAtomicEdit()/endAtomicEdit().
		textArea.beginAtomicEdit();
		try {
			type(textArea, "\n");
		} finally {
			textArea.endAtomicEdit();
		}

		type(textArea, "bar");

		Assertions.assertEquals("foo\nbar", textArea.getText());

		// "bar" is undone as its own edit.
		textArea.undoLastAction();
		Assertions.assertEquals("foo\n", textArea.getText());

		// The atomically-inserted newline is undone separately, just like a
		// plain (non-atomic) newline insertion would be.
		textArea.undoLastAction();
		Assertions.assertEquals("foo", textArea.getText());

		// "foo" is undone as its own edit.
		textArea.undoLastAction();
		Assertions.assertEquals("", textArea.getText());

		Assertions.assertFalse(textArea.canUndo());
	}


	@Test
	void testUndoableEditHappened_multipleNewLinesAreSeparateEdits() throws BadLocationException {

		RTextArea textArea = new RTextArea();

		type(textArea, "\n");
		type(textArea, "\n");

		Assertions.assertEquals("\n\n", textArea.getText());

		textArea.undoLastAction();
		Assertions.assertEquals("\n", textArea.getText());

		textArea.undoLastAction();
		Assertions.assertEquals("", textArea.getText());

		Assertions.assertFalse(textArea.canUndo());
	}


	@Test
	void testIsEnabled_defaultsToTrue() {
		RTextArea textArea = new RTextArea();
		Assertions.assertTrue(textArea.getUndoManager().isEnabled());
	}


	@Test
	void testSetEnabled_false_noLongerRecordsEdits() throws BadLocationException {

		RTextArea textArea = new RTextArea();
		RUndoManager undoManager = textArea.getUndoManager();

		undoManager.setEnabled(false);
		Assertions.assertFalse(undoManager.isEnabled());

		type(textArea, "foo");

		Assertions.assertEquals("foo", textArea.getText());
		Assertions.assertFalse(textArea.canUndo());
	}


	@Test
	void testSetEnabled_false_discardsExistingEdits() throws BadLocationException {

		RTextArea textArea = new RTextArea();
		RUndoManager undoManager = textArea.getUndoManager();

		type(textArea, "foo");
		Assertions.assertTrue(textArea.canUndo());

		undoManager.setEnabled(false);
		Assertions.assertFalse(textArea.canUndo());
	}


	@Test
	void testSetEnabled_false_endsInProgressAtomicEdit() throws BadLocationException {

		RTextArea textArea = new RTextArea();
		RUndoManager undoManager = textArea.getUndoManager();

		textArea.beginAtomicEdit();
		try {
			type(textArea, "foo");
			undoManager.setEnabled(false);
		} finally {
			// Should be a no-op since the manager is disabled, and must not
			// throw despite the internal atomic edit depth being reset.
			textArea.endAtomicEdit();
		}

		Assertions.assertFalse(textArea.canUndo());
	}


	@Test
	void testSetEnabled_true_afterBeingDisabled_resumesRecordingEdits() throws BadLocationException {

		RTextArea textArea = new RTextArea();
		RUndoManager undoManager = textArea.getUndoManager();

		undoManager.setEnabled(false);
		type(textArea, "foo");

		undoManager.setEnabled(true);
		Assertions.assertTrue(undoManager.isEnabled());
		type(textArea, "bar");

		Assertions.assertEquals("foobar", textArea.getText());
		Assertions.assertTrue(textArea.canUndo());

		textArea.undoLastAction();
		Assertions.assertEquals("foo", textArea.getText());
	}


	@Test
	void testSetEnabled_sameValue_isNoOp() throws BadLocationException {

		RTextArea textArea = new RTextArea();
		RUndoManager undoManager = textArea.getUndoManager();

		type(textArea, "foo");
		Assertions.assertTrue(textArea.canUndo());

		undoManager.setEnabled(true);

		Assertions.assertTrue(textArea.canUndo());
		textArea.undoLastAction();
		Assertions.assertEquals("", textArea.getText());
	}


	@Test
	void testUndo_insideAtomicEdit_undoesTheAtomicEditsText() throws BadLocationException {

		RTextArea textArea = new RTextArea();
		insertAtEnd(textArea, "a");

		textArea.beginAtomicEdit();
		insertAtEnd(textArea, "b");
		textArea.undoLastAction();
		Assertions.assertEquals("a", textArea.getText());
		insertAtEnd(textArea, "c");
		textArea.endAtomicEdit();

		Assertions.assertEquals("ac", textArea.getText());
		textArea.undoLastAction();
		Assertions.assertEquals("a", textArea.getText());
		textArea.undoLastAction();
		Assertions.assertEquals("", textArea.getText());
	}


	@Test
	void testUndo_insideAtomicEdit_undoHistorySurvivesTheUndoLimit() throws BadLocationException {

		RTextArea textArea = new RTextArea();
		insertAtEnd(textArea, "a");

		textArea.beginAtomicEdit();
		insertAtEnd(textArea, "b");
		textArea.undoLastAction();
		insertAtEnd(textArea, "c");
		textArea.endAtomicEdit();

		// Two characters inserted away from the caret move it by more than
		// one, so each insert is its own undo entry, and the entries above are
		// trimmed once the undo limit is reached
		Assertions.assertDoesNotThrow(() -> {
			for (int i = 0; i < 150; i++) {
				textArea.getDocument().insertString(0, "xx", null);
				textArea.setCaretPosition(textArea.getDocument().getLength());
			}
		});
		Assertions.assertTrue(textArea.canUndo());
		int length = textArea.getDocument().getLength();
		textArea.undoLastAction();
		Assertions.assertEquals(length - 2, textArea.getDocument().getLength());
	}


	@Test
	void testRedo_insideAtomicEditWithChanges_isUnavailable() throws BadLocationException {

		RTextArea textArea = new RTextArea();
		insertAtEnd(textArea, "a");
		textArea.undoLastAction();

		textArea.beginAtomicEdit();
		insertAtEnd(textArea, "b");
		Assertions.assertFalse(textArea.canRedo());
		textArea.redoLastAction();
		Assertions.assertEquals("b", textArea.getText());
		textArea.endAtomicEdit();

		Assertions.assertFalse(textArea.canRedo());
		textArea.undoLastAction();
		Assertions.assertEquals("", textArea.getText());
	}


	@Test
	void testRedo_insideAtomicEditWithoutChanges_redoesTheUndoneEdit() throws BadLocationException {

		RTextArea textArea = new RTextArea();
		insertAtEnd(textArea, "a");
		textArea.undoLastAction();

		textArea.beginAtomicEdit();
		textArea.redoLastAction();
		Assertions.assertEquals("a", textArea.getText());
		textArea.endAtomicEdit();

		textArea.undoLastAction();
		Assertions.assertEquals("", textArea.getText());
	}


	@Test
	void testUndo_repeatedInsideAtomicEdit_keepsTheRedoList() throws BadLocationException {

		RTextArea textArea = new RTextArea();
		insertAtEnd(textArea, "aaa");
		insertAt(textArea, 0, "b");

		textArea.beginAtomicEdit();
		textArea.undoLastAction();
		textArea.undoLastAction();
		textArea.endAtomicEdit();
		Assertions.assertEquals("", textArea.getText());

		textArea.redoLastAction();
		Assertions.assertEquals("aaa", textArea.getText());
		textArea.redoLastAction();
		Assertions.assertEquals("baaa", textArea.getText());
	}


	@Test
	void testEndAtomicEdit_undoesAsOneEntry() throws BadLocationException {

		RTextArea textArea = new RTextArea();
		insertAtEnd(textArea, "abc");

		textArea.beginAtomicEdit();
		insertAt(textArea, 0, "1");
		insertAtEnd(textArea, "2");
		textArea.endAtomicEdit();
		textArea.undoLastAction();

		Assertions.assertEquals("abc", textArea.getText());
	}


	@Test
	void testUndo_insideNestedAtomicEdit_undoesTheAtomicEditsText() throws BadLocationException {

		RTextArea textArea = new RTextArea();
		insertAtEnd(textArea, "base");

		textArea.beginAtomicEdit();
		textArea.beginAtomicEdit();
		insertAtEnd(textArea, " one");
		textArea.undoLastAction();
		Assertions.assertEquals("base", textArea.getText());
		insertAtEnd(textArea, " two");
		textArea.endAtomicEdit();
		insertAt(textArea, 0, "X");
		textArea.endAtomicEdit();

		Assertions.assertEquals("Xbase two", textArea.getText());
		textArea.undoLastAction();
		Assertions.assertEquals("base", textArea.getText(), "the outer atomic edit must undo as one entry");
		textArea.undoLastAction();
		Assertions.assertEquals("", textArea.getText());
	}


	@Test
	void testEndAtomicEdit_onlyInsignificantEdits_keepsTheRedoList() throws BadLocationException {

		RTextArea textArea = new RTextArea();
		insertAtEnd(textArea, "a");
		textArea.undoLastAction();

		textArea.beginAtomicEdit();
		for (UndoableEditListener l : ((AbstractDocument)textArea.getDocument()).getUndoableEditListeners()) {
			l.undoableEditHappened(new UndoableEditEvent(textArea.getDocument(), new InsignificantEdit()));
		}
		Assertions.assertTrue(textArea.canRedo());
		textArea.endAtomicEdit();

		Assertions.assertTrue(textArea.canRedo());
		textArea.redoLastAction();
		Assertions.assertEquals("a", textArea.getText());
	}


	@Test
	void testEndAtomicEdit_emptyAtomicEdit_keepsTheRedoList() throws BadLocationException {

		RTextArea textArea = new RTextArea();
		insertAtEnd(textArea, "a");
		textArea.undoLastAction();

		textArea.beginAtomicEdit();
		textArea.endAtomicEdit();

		Assertions.assertTrue(textArea.canRedo());
		textArea.redoLastAction();
		Assertions.assertEquals("a", textArea.getText());
	}


	private static void insertAtEnd(RTextArea textArea, String text) throws BadLocationException {
		insertAt(textArea, textArea.getDocument().getLength(), text);
	}


	/**
	 * Moves the caret away first, so that each insert is its own undo entry.
	 */
	private static void insertAt(RTextArea textArea, int offset, String text) throws BadLocationException {
		textArea.setCaretPosition(offset);
		textArea.getDocument().insertString(offset, text, null);
		textArea.setCaretPosition(offset + text.length());
	}


	/**
	 * An edit that changes nothing, like one that only restores the caret.
	 */
	private static final class InsignificantEdit extends AbstractUndoableEdit {

		@Override
		public boolean isSignificant() {
			return false;
		}
	}


}
