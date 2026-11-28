# Lyricon API

- **音乐 App** 接入 `provider`：上报当前歌曲、歌词和播放进度。
- **展示端** 接入 `subscriber`：订阅当前活跃播放器，拿到歌词与状态。
- 两端互不相识，由系统侧的词幕服务负责调度。

```mermaid
flowchart LR
    subgraph providerSide["提供端"]
        App["音乐 App<br/>provider"]
    end

    subgraph systemSide["系统侧"]
        Service["词幕服务<br/>活跃播放器调度"]
    end

    subgraph viewerSide["展示端"]
        Viewer["歌词展示端<br/>subscriber"]
    end

    App <-->|"注册 / 回执"| Service
    Viewer <-->|"注册 / 回执"| Service
    App -->|"歌曲 / 歌词 / 播放状态 / 进度"| Service
    Service -->|"歌词 / 播放状态 / 进度"| Viewer
    Service -->|"切歌、跳转、显示开关"| Viewer
    Service -.->|"播放位置（共享内存）"| Viewer
```

## 开始使用

- [开发歌词源](docs/provider.md)
- [订阅歌词](docs/subscriber.md)