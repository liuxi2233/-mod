# GitHub 更新流程

## 每次更新时：

### 1. 只复制变化的文件到 `GitHub发布/` 文件夹

**示例场景**：
- 只改了 jar → 只放 `wheelcha-1.1.0-mc1.20.1-forge.jar`
- 改了源码 → 只复制变化的 `.java` 文件到 `source/src/...` 对应路径
- 更新了文档 → 只复制 `README.md` 或 `CHANGELOG.md`
- 改了模型/贴图 → 只复制变化的 `.json` 或 `.png`

### 2. 保持版本号同步

每次更新要改这几个地方：
- `build.gradle` → `version = '1.1.0'`
- `CHANGELOG.md` → 添加新版本条目
- `gradle.properties`（如果有 mod_version）

### 3. 构建并测试

```powershell
$env:JAVA_HOME='D:\MinecraftTools\jdk17\PFiles64\Microsoft\jdk-17.0.21.103-hotspot'
$env:GRADLE_USER_HOME='D:\qw\tools\.gradle'
& 'D:\qw\tools\gradle-8.10.2\bin\gradle.bat' --offline --console=plain -p 'D:\qw\wheelcha-mod' build
```

### 4. 上传到 GitHub

- **Release 附件**：只上传 jar
- **仓库代码**：只替换变化的文件（用 GitHub 网页的 "Upload files" 或 git 命令）

---

## 目录结构建议

```
GitHub发布/
├── wheelcha-1.1.0-mc1.20.1-forge.jar    # 本次更新的 jar
├── RELEASE_DESCRIPTION.md                # Release 文案
├── source/                              # 源码（只保留变化的文件）
│   ├── src/main/java/...               # 变化的 .java 文件
│   ├── src/main/resources/...          # 变化的模型/贴图/配置
│   ├── README.md                       # 如果有更新
│   └── CHANGELOG.md                    # 如果有更新
└── UPDATE_GUIDE.md                      # 这个文件
```

---

## 快速复制命令

### 复制单个变化的源码文件

```powershell
# 例如：只复制 BossFx.java
Copy-Item 'D:\qw\wheelcha-mod\src\main\java\com\xiaojing\wheelcha\entity\BossFx.java' `
          'D:\qw\wheelcha-mod\release\GitHub发布\source\src\main\java\com\xiaojing\wheelcha\entity\' `
          -Force
```

### 复制更新的文档

```powershell
# README.md
Copy-Item 'D:\qw\wheelcha-mod\README.md' `
          'D:\qw\wheelcha-mod\release\GitHub发布\source\README.md' `
          -Force

# CHANGELOG.md
Copy-Item 'D:\qw\wheelcha-mod\CHANGELOG.md' `
          'D:\qw\wheelcha-mod\release\GitHub发布\source\CHANGELOG.md' `
          -Force
```

### 复制新构建的 jar

```powershell
Copy-Item 'D:\qw\wheelcha-mod\build\libs\wheelcha-1.1.0.jar' `
          'D:\qw\wheelcha-mod\release\GitHub发布\wheelcha-1.1.0-mc1.20.1-forge.jar' `
          -Force
```

---

## 下次更新时我会：

1. 告诉你改了哪些文件
2. 把这些文件复制到 `GitHub发布/` 对应位置
3. 你直接拖到 GitHub 就行

**这样每次只传几 KB，不用传几百 KB 的完整源码包！**