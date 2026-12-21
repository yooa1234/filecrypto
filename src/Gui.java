import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import javax.swing.*;
import javax.swing.event.*;
import javax.crypto.AEADBadTagException;

// 메인 프레임
public class Gui extends JFrame {
	public Gui() {
		setTitle("파일암복호화 프로그램");
		setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
		Container c = getContentPane();
		c.setLayout(new BorderLayout());

		c.add(new Input(), BorderLayout.CENTER);

		setSize(500,500);
		setLocationRelativeTo(null);
		setVisible(true);
	}

	public static void main(String[] args) {
		SwingUtilities.invokeLater(() -> new Gui());
	}
}

// 입력 화면과 암호화 파일 목록 패널
class Input extends JPanel {
	FileListManager FM = new FileListManager();                   // 목록 파일 관리
	DefaultListModel<String> model = new DefaultListModel<>();    // 목록 데이터
	JList<String> jl = new JList<>(model);                        // 목록 화면

	ButtonGroup group = new ButtonGroup();                        // 라디오 버튼 묶음
	JRadioButton en = new JRadioButton("암호화", true);            // 암호화 모드
	JRadioButton de = new JRadioButton("복호화");                  // 복호화 모드

	JTextField path = new JTextField(30);                         // 파일 경로 입력칸
	JButton find = new JButton("찾아보기");                        // 파일 선택 버튼

	JPasswordField make = new JPasswordField(15);                 // 비밀번호 입력칸
	JPasswordField confirm = new JPasswordField(15);              // 비밀번호 확인칸
	JLabel confirmLabel = new JLabel("비밀번호 확인");              // 확인칸 라벨

	JButton play = new JButton("실행");                            // 실행 버튼
	JLabel status = new JLabel(" ");  // 상태 표시

	private JPanel wrap(JComponent c, int align) {
		JPanel p = new JPanel(new FlowLayout(align, 0, 0));
		p.add(c);
		return p;
	}
	// 화면 구성, 목록 불러오기, 이벤트 등록
	public Input() {
		group.add(en);
		group.add(de);

		JPanel form = new JPanel(new GridLayout(6, 3));
		form.add(new JLabel("작업"));
		form.add(en);
		form.add(de);

		form.add(new JLabel("파일경로"));
		form.add(path);
		form.add(wrap(find, FlowLayout.CENTER));;

		form.add(new JLabel("비밀번호(8자 이상)"));
		form.add(make);
		form.add(new JLabel(""));

		form.add(confirmLabel);
		form.add(confirm);
		form.add(new JLabel(""));

		form.add(new JLabel(""));
		form.add(wrap(play, FlowLayout.CENTER));
		form.add(new JLabel(""));

		form.add(new JLabel("상태"));
		form.add(status);
		form.add(new JLabel(""));

		jl.setVisibleRowCount(5);
		JScrollPane listPane = new JScrollPane(jl);
		listPane.setBorder(BorderFactory.createTitledBorder("암호화된 파일 목록 (클릭하면 경로 입력)"));

		setLayout(new BorderLayout());
		add(form, BorderLayout.NORTH);
		add(listPane, BorderLayout.CENTER);

		try {
			for (String p : FM.open()) {
				model.addElement(p);
			}
		} catch (IOException e) {
			JOptionPane.showMessageDialog(this, "파일 목록을 불러오지 못했습니다: " + e.getMessage(),
					"경고", JOptionPane.WARNING_MESSAGE);
		}

		MyActionListener listener = new MyActionListener();
		find.addActionListener(listener);
		play.addActionListener(listener);
		en.addActionListener(listener);
		de.addActionListener(listener);

		// 목록 클릭 시 경로칸에 입력하고 복호화 모드로 전환
		jl.addListSelectionListener(new ListSelectionListener() {
			@Override
			public void valueChanged(ListSelectionEvent e) {
				if (e.getValueIsAdjusting()) return;
				String p = jl.getSelectedValue();
				if (p != null) {
					path.setText(p);
					de.setSelected(true);
					setConfirmVisible(false);
				}
			}
		});
	}

	// 비밀번호 확인칸 보이기/숨기기
	private void setConfirmVisible(boolean show) {
		confirmLabel.setVisible(show);
		confirm.setVisible(show);
	}

	// 현재 목록을 파일에 저장
	private void saveList() {
		Vector<String> v = new Vector<>();
		for (int i = 0; i < model.size(); i++) {
			v.add(model.get(i));
		}
		try {
			FM.close(v);
		} catch (IOException e) {
			JOptionPane.showMessageDialog(this, "파일 목록을 저장하지 못했습니다: " + e.getMessage(),
					"경고", JOptionPane.WARNING_MESSAGE);
		}
	}

	// 찾아보기, 모드 선택, 실행 버튼 이벤트 처리
	private class MyActionListener implements ActionListener {
		@Override
		public void actionPerformed(ActionEvent e) {
			Object src = e.getSource();

			if (src == find) {
				JFileChooser fc = new JFileChooser();
				if (fc.showOpenDialog(Input.this) == JFileChooser.APPROVE_OPTION) {
					path.setText(fc.getSelectedFile().getAbsolutePath());
				}
			}
			else if (src == en || src == de) {
				setConfirmVisible(en.isSelected());
				path.setText("");
			}
			else if (src == play) {
				startWork();
			}
		}
	}

	// 입력값 검사 후 암복호화 스레드 시작
	private void startWork() {
		boolean encryptMode = en.isSelected();
		File file = new File(path.getText().trim());
		char[] pw = make.getPassword();
		char[] pw2 = confirm.getPassword();

		String error = null;
		if (path.getText().trim().isEmpty()) {
			error = "파일을 선택하세요.";
		}
		else if (!file.isFile()) {
			error = "파일을 찾을 수 없습니다.";
		}
		else if (pw.length == 0) {
			error = "비밀번호를 입력하세요.";
		}
		else if (encryptMode && pw.length < 8) {
			error = "비밀번호는 8자 이상이어야 합니다.";
		}
		else if (encryptMode && !Arrays.equals(pw, pw2)) {
			error = "확인 비밀번호가 다릅니다. 다시 입력해주세요.";
		}
		else if (!encryptMode && !file.getName().endsWith(CryptoService.ENC_EXT)) {
			error = ".enc 파일을 선택하세요.";
		}

		Arrays.fill(pw2, '\0');
		make.setText("");
		confirm.setText("");

		if (error != null) {
			Arrays.fill(pw, '\0');
			JOptionPane.showMessageDialog(this, error, "입력 오류", JOptionPane.ERROR_MESSAGE);
			return;
		}

		play.setEnabled(false);
		status.setText("작업 중...");
		new CryptoThread(encryptMode, file, pw).start();
	}

	// 암복호화를 실행하는 작업 스레드
	class CryptoThread extends Thread {
		private final boolean encryptMode;   // true: 암호화, false: 복호화
		private final File file;             // 입력 파일
		private final char[] pw;             // 비밀번호

		CryptoThread(boolean encryptMode, File file, char[] pw) {
			this.encryptMode = encryptMode;
			this.file = file;
			this.pw = pw;
		}

		// 암복호화 실행 후 결과를 화면에 전달
		@Override
		public void run() {
			String message;
			int type = JOptionPane.INFORMATION_MESSAGE;
			boolean success = false;
			File out = null;
			try {
				out = CryptoService.makeOutputFile(file, encryptMode);
				if (encryptMode) {
					CryptoService.encrypt(file, out, pw);
					message = "암호화 완료: " + out.getName();

					 File check = File.createTempFile("verify", null);
				        try {
				            CryptoService.decrypt(out, check, pw);
				            byte[] a = Files.readAllBytes(file.toPath());
				            byte[] b = Files.readAllBytes(check.toPath());
				            if (Arrays.equals(a, b) && file.delete()) {
				                message += " (원본 삭제됨)";
				            }
				            else {
				                message += " (검증 실패로 원본을 남겨 둠)";
				            }
				        } finally {
				            check.delete();
				        }
				}
				else {
					CryptoService.decrypt(file, out, pw);
					message = "복호화 완료: " + out.getName();
					if (file.delete()) {
					    message += " (암호화 파일 삭제)";
					}
					else {
					    message += " (암호화 파일을 지우지 못함)";
					}
				}
				success = true;
			} catch (AEADBadTagException ex) {
				message = "비밀번호가 틀렸거나 파일이 손상되었습니다.";
				type = JOptionPane.ERROR_MESSAGE;
			} catch (Exception ex) {
				message = "오류: " + ex.getMessage();
				type = JOptionPane.ERROR_MESSAGE;
			} finally {
				Arrays.fill(pw, '\0');
			}

			final String msg = message;
			final int msgType = type;
			final boolean ok = success;
			final String outPath = (out != null) ? out.getAbsolutePath() : null;
			final String inPath = file.getAbsolutePath();

			// 화면은 EDT(Swing 이벤트 스레드)에서만 바꿔야 하므로, invokeLater로 화면 갱신 작업을 EDT에 넘김
			SwingUtilities.invokeLater(new Runnable() {
				public void run() {
					if (ok && encryptMode) {
						path.setText("");
						if (!model.contains(outPath)) model.addElement(outPath);
						saveList();
					}
					else if (ok) {
						path.setText("");
						model.removeElement(inPath);
						saveList();
					}
					status.setText(msg);
					play.setEnabled(true);
					JOptionPane.showMessageDialog(Input.this, msg, "결과", msgType);
				}
			});
		}
	}
}
