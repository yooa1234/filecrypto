import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

// 암호화한 파일 경로 목록을 텍스트 파일에 저장·불러오기
public class FileListManager {
	private final File infFile = new File("fileList.txt");   // 목록 파일

	// 목록 불러오기 (없는 파일은 제외, 목록 파일이 없으면 빈 목록)
	public Vector<String> open() throws IOException {
		Vector<String> fileInf = new Vector<>();
		if (!infFile.exists()) {
			return fileInf;
		}
		try (BufferedReader br = new BufferedReader(new InputStreamReader(
				new FileInputStream(infFile), StandardCharsets.UTF_8))) {
			String line;
			while ((line = br.readLine()) != null) {
				line = line.trim();
				if (!line.isEmpty() && new File(line).exists()) {
					fileInf.add(line);
				}
			}
		}
		return fileInf;
	}

	// 목록 전체를 파일에 다시 쓰기
	public void close(Vector<String> paths) throws IOException {
		try (BufferedWriter bw = new BufferedWriter(new OutputStreamWriter(
				new FileOutputStream(infFile, false), StandardCharsets.UTF_8))) {
			for (String p : paths) {
				bw.write(p);
				bw.newLine();
			}
		}
	}
}
