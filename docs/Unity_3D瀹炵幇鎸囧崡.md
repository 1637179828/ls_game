# Unity 3D 方块世界 — 详细实现指南

**关联文档：** [游戏需求文档.md](./游戏需求文档.md)  
**引擎：** Unity 2022.3 LTS + URP  
**目标：** 实现类似《我的世界》的 3D 体素世界（放置/破坏方块、第一/第三人称、昼夜光照）

---

## 目录

1. [整体架构](#1-整体架构)
2. [坐标系与方块数据](#2-坐标系与方块数据)
3. [区块（Chunk）系统](#3-区块chunk系统)
4. [Mesh 生成（核心）](#4-mesh-生成核心)
5. [贴图图集（Texture Atlas）](#5-贴图图集texture-atlas)
6. [世界生成（3D 地形）](#6-世界生成3d-地形)
7. [玩家 3D 控制器与相机](#7-玩家-3d-控制器与相机)
8. [方块交互（射线检测）](#8-方块交互射线检测)
9. [URP 渲染与光照](#9-urp-渲染与光照)
10. [性能优化](#10-性能优化)
11. [分步实施顺序](#11-分步实施顺序)

---

## 1. 整体架构

### 1.1 数据流

```
WorldGenerator（噪声算法）
        ↓ 生成方块 ID 数组
Chunk（16×256×16 方块数据）
        ↓ 遍历暴露面
ChunkMeshBuilder（构建 Mesh）
        ↓
MeshFilter + MeshRenderer（1 个 Draw Call / 区块）
        ↓
URP 渲染到屏幕
```

### 1.2 关键原则

| 原则 | 说明 |
|------|------|
| **数据与渲染分离** | 方块逻辑存 `byte[]`，Mesh 只是可视化 |
| **按区块加载** | 不要一次生成整个世界 Mesh，按玩家位置动态加载 |
| **只渲染暴露面** | 被相邻方块挡住的面不生成，减少 70%+ 顶点 |
| **共用材质** | 所有方块用 1 张 Atlas + 1 个 Material，利于合批 |

### 1.3 场景层级结构

```
Game (Scene)
├── WorldManager          ← 管理所有 Chunk 的加载/卸载
├── Directional Light     ← 太阳（昼夜旋转）
├── Global Volume         ← 后处理（黑夜 Vignette）
├── Player
│   ├── CharacterController
│   ├── PlayerCamera      ← 第一/第三人称相机
│   └── BlockInteractor   ← 射线挖/放方块
└── Chunks (运行时动态生成)
    ├── Chunk_0_0
    ├── Chunk_0_1
    └── ...
```

---

## 2. 坐标系与方块数据

### 2.1 坐标约定

```
Unity 世界坐标：
  X → 东
  Y → 上（高度）
  Z → 北

方块网格坐标（BlockPos）：
  1 格 = 1 Unity 单位（1m）
  方块中心在 (x+0.5, y+0.5, z+0.5)
```

### 2.2 方块 ID 枚举

```csharp
public enum BlockType : byte
{
    Air = 0,
    Grass = 1,
    Dirt = 2,
    Stone = 3,
    Log = 4,
    Leaves = 5,
    Sand = 6,
    CoalOre = 7,
    IronOre = 8,
    GoldOre = 9,
    DiamondOre = 10,
    Water = 11,
}
```

### 2.3 方块定义（ScriptableObject）

```csharp
[CreateAssetMenu(menuName = "Game/Block Definition")]
public class BlockDefinition : ScriptableObject
{
    public BlockType blockType;
    public string displayName;
    public bool isSolid = true;       // 是否阻挡移动/遮挡面
    public bool isTransparent;        // 树叶、水 → 只渲染外表面
    public float hardness = 1f;         // 挖掘耗时（秒）
    public ItemDefinition dropItem;     // 破坏后掉落
    public int atlasIndex;              // 贴图在 Atlas 中的索引

    // 六面贴图索引（草方块顶/侧/底不同）
    public int atlasTop;
    public int atlasBottom;
    public int atlasSide;
}
```

### 2.4 方块注册表

```csharp
public class BlockRegistry : ScriptableObject
{
    public BlockDefinition[] blocks;

    private Dictionary<BlockType, BlockDefinition> _map;

    public BlockDefinition Get(BlockType type)
    {
        _map ??= blocks.ToDictionary(b => b.blockType);
        return _map.GetValueOrDefault(type);
    }

    public bool IsSolid(BlockType type)
    {
        var def = Get(type);
        return def != null && def.isSolid;
    }
}
```

---

## 3. 区块（Chunk）系统

### 3.1 参数

| 参数 | 推荐值 | 说明 |
|------|--------|------|
| `CHUNK_SIZE` | 16 | X/Z 方向方块数 |
| `CHUNK_HEIGHT` | 256 | Y 方向最大高度 |
| `VIEW_DISTANCE` | 4 | 玩家周围加载几个区块（4 = 9×9 区块） |

### 3.2 Chunk 数据结构

```csharp
public class Chunk
{
    public const int SIZE = 16;
    public const int HEIGHT = 256;

    public Vector2Int ChunkCoord;           // 区块坐标（非方块坐标）
    public byte[,,] Blocks;                  // [x, y, z] 方块 ID
    public bool IsDirty = true;             // 是否需要重建 Mesh
    public GameObject ChunkObject;          // 挂载 Mesh 的 GameObject

    public Chunk(Vector2Int coord)
    {
        ChunkCoord = coord;
        Blocks = new byte[SIZE, HEIGHT, SIZE];
    }

    // 本地坐标 → 方块类型
    public BlockType GetBlock(int x, int y, int z)
    {
        if (!IsInBounds(x, y, z)) return BlockType.Air;
        return (BlockType)Blocks[x, y, z];
    }

    public void SetBlock(int x, int y, int z, BlockType type)
    {
        if (!IsInBounds(x, y, z)) return;
        Blocks[x, y, z] = (byte)type;
        IsDirty = true;
    }

    private bool IsInBounds(int x, int y, int z)
        => x >= 0 && x < SIZE && y >= 0 && y < HEIGHT && z >= 0 && z < SIZE;

    // 世界方块坐标 → 区块本地坐标
    public static Vector2Int WorldToChunkCoord(int worldX, int worldZ)
        => new(worldX / SIZE, worldZ / SIZE);

    public static Vector3Int WorldToLocal(int worldX, int worldY, int worldZ)
        => new(worldX & (SIZE - 1), worldY, worldZ & (SIZE - 1));
}
```

> **技巧：** `x & (SIZE - 1)` 等价于 `x % SIZE`（SIZE 必须是 2 的幂）。

### 3.3 WorldManager — 动态加载/卸载

```csharp
public class WorldManager : MonoBehaviour
{
    [SerializeField] private int viewDistance = 4;
    [SerializeField] private BlockRegistry blockRegistry;
    [SerializeField] private Material chunkMaterial;

    private Dictionary<Vector2Int, Chunk> _chunks = new();
    private Transform _player;
    private Vector2Int _lastPlayerChunk;

    private void Update()
    {
        var playerChunk = Chunk.WorldToChunkCoord(
            (int)_player.position.x, (int)_player.position.z);

        if (playerChunk != _lastPlayerChunk)
        {
            _lastPlayerChunk = playerChunk;
            UpdateLoadedChunks(playerChunk);
        }

        // 每帧重建最多 2 个 Dirty 区块（分帧避免卡顿）
        RebuildDirtyChunks(maxPerFrame: 2);
    }

    private void UpdateLoadedChunks(Vector2Int center)
    {
        var needed = new HashSet<Vector2Int>();

        for (int dx = -viewDistance; dx <= viewDistance; dx++)
        for (int dz = -viewDistance; dz <= viewDistance; dz++)
        {
            var coord = center + new Vector2Int(dx, dz);
            needed.Add(coord);
            if (!_chunks.ContainsKey(coord))
                LoadChunk(coord);
        }

        // 卸载远处区块
        foreach (var coord in _chunks.Keys.ToList())
        {
            if (!needed.Contains(coord))
                UnloadChunk(coord);
        }
    }

    private void LoadChunk(Vector2Int coord)
    {
        var chunk = new Chunk(coord);
        WorldGenerator.Generate(chunk);          // 填充方块数据

        var go = new GameObject($"Chunk_{coord.x}_{coord.y}");
        go.transform.parent = transform;
        go.transform.position = new Vector3(coord.x * Chunk.SIZE, 0, coord.y * Chunk.SIZE);
        chunk.ChunkObject = go;

        _chunks[coord] = chunk;
        chunk.IsDirty = true;
    }

    // 跨区块查询方块（Mesh 生成时需要查相邻区块）
    public BlockType GetBlockAt(int worldX, int worldY, int worldZ)
    {
        var chunkCoord = Chunk.WorldToChunkCoord(worldX, worldZ);
        if (!_chunks.TryGetValue(chunkCoord, out var chunk))
            return BlockType.Air;

        var local = Chunk.WorldToLocal(worldX, worldY, worldZ);
        return chunk.GetBlock(local.x, local.y, local.z);
    }

    public void SetBlockAt(int worldX, int worldY, int worldZ, BlockType type)
    {
        var chunkCoord = Chunk.WorldToChunkCoord(worldX, worldZ);
        if (!_chunks.TryGetValue(chunkCoord, out var chunk)) return;

        var local = Chunk.WorldToLocal(worldX, worldY, worldZ);
        chunk.SetBlock(local.x, local.y, local.z, type);

        // 若修改在区块边界，相邻区块也需重建
        MarkNeighborsDirtyIfOnEdge(chunk, local);
    }
}
```

---

## 4. Mesh 生成（核心）

这是 3D 方块世界最关键的部分：**把方块数据变成 GPU 能渲染的 Mesh**。

### 4.1 基本原理

每个方块是一个 1×1×1 的立方体，共 6 个面。对于每个方块：
1. 检查 6 个方向的相邻方块
2. 如果相邻是空气或非实心方块 → 该面**暴露**，需要生成
3. 如果相邻是实心方块 → 该面被遮挡，**跳过**

### 4.2 单面顶点数据

一个面 = 4 个顶点 + 4 个 UV + 2 个三角形（6 索引）：

```
面的法线方向决定 4 个顶点位置：

  Top (+Y):    (0,1,0) (1,1,0) (1,1,1) (0,1,1)
  Bottom (-Y): (0,0,1) (1,0,1) (1,0,0) (0,0,0)
  North (+Z):  ...
  South (-Z):  ...
  East (+X):   ...
  West (-X):   ...
```

### 4.3 ChunkMeshBuilder 完整实现

```csharp
public static class ChunkMeshBuilder
{
    // 六个方向的偏移量
    private static readonly Vector3Int[] FaceChecks =
    {
        new( 0,  1,  0),  // Top
        new( 0, -1,  0),  // Bottom
        new( 0,  0,  1),  // North (+Z)
        new( 0,  0, -1),  // South (-Z)
        new( 1,  0,  0),  // East (+X)
        new(-1,  0,  0),  // West (-X)
    };

    public static Mesh Build(Chunk chunk, WorldManager world, BlockRegistry registry)
    {
        var vertices  = new List<Vector3>();
        var uvs       = new List<Vector2>();
        var triangles = new List<int>();

        int worldBaseX = chunk.ChunkCoord.x * Chunk.SIZE;
        int worldBaseZ = chunk.ChunkCoord.y * Chunk.SIZE;

        for (int x = 0; x < Chunk.SIZE; x++)
        for (int y = 0; y < Chunk.HEIGHT; y++)
        for (int z = 0; z < Chunk.SIZE; z++)
        {
            var blockType = chunk.GetBlock(x, y, z);
            if (blockType == BlockType.Air) continue;

            var def = registry.Get(blockType);
            if (def == null) continue;

            int wx = worldBaseX + x;
            int wz = worldBaseZ + z;

            for (int face = 0; face < 6; face++)
            {
                var offset = FaceChecks[face];
                var neighbor = world.GetBlockAt(wx + offset.x, y + offset.y, wz + offset.z);

                // 邻居是实心 → 面被遮挡
                if (registry.IsSolid(neighbor)) continue;

                AddFace(vertices, uvs, triangles, x, y, z, face, def, registry);
            }
        }

        var mesh = new Mesh();
        mesh.indexFormat = vertices.Count > 65535
            ? UnityEngine.Rendering.IndexFormat.UInt32
            : UnityEngine.Rendering.IndexFormat.UInt16;

        mesh.SetVertices(vertices);
        mesh.SetUVs(0, uvs);
        mesh.SetTriangles(triangles, 0);
        mesh.RecalculateNormals();   // 自动算法线
        mesh.RecalculateBounds();
        return mesh;
    }

    private static void AddFace(
        List<Vector3> verts, List<Vector2> uvs, List<int> tris,
        int x, int y, int z, int faceIndex, BlockDefinition def, BlockRegistry registry)
    {
        int vertStart = verts.Count;
        int atlasIdx = faceIndex switch
        {
            0 => def.atlasTop,
            1 => def.atlasBottom,
            _ => def.atlasSide
        };

        // 获取该面 4 个顶点的本地坐标
        GetFaceVertices(faceIndex, x, y, z, out var v0, out var v1, out var v2, out var v3);

        verts.Add(v0); verts.Add(v1); verts.Add(v2); verts.Add(v3);

        // UV 映射到 Atlas 对应格子
        GetFaceUVs(atlasIdx, out var uv0, out var uv1, out var uv2, out var uv3);
        uvs.Add(uv0); uvs.Add(uv1); uvs.Add(uv2); uvs.Add(uv3);

        // 两个三角形（注意顶点顺序决定法线方向）
        tris.Add(vertStart);
        tris.Add(vertStart + 1);
        tris.Add(vertStart + 2);
        tris.Add(vertStart);
        tris.Add(vertStart + 2);
        tris.Add(vertStart + 3);
    }

    private static void GetFaceVertices(int face, int x, int y, int z,
        out Vector3 a, out Vector3 b, out Vector3 c, out Vector3 d)
    {
        switch (face)
        {
            case 0: // Top
                a = new Vector3(x,   y+1, z);   b = new Vector3(x+1, y+1, z);
                c = new Vector3(x+1, y+1, z+1); d = new Vector3(x,   y+1, z+1);
                break;
            case 1: // Bottom
                a = new Vector3(x,   y, z+1);   b = new Vector3(x+1, y, z+1);
                c = new Vector3(x+1, y, z);     d = new Vector3(x,   y, z);
                break;
            case 2: // North (+Z)
                a = new Vector3(x,   y,   z+1); b = new Vector3(x+1, y,   z+1);
                c = new Vector3(x+1, y+1, z+1); d = new Vector3(x,   y+1, z+1);
                break;
            case 3: // South (-Z)
                a = new Vector3(x+1, y,   z);   b = new Vector3(x,   y,   z);
                c = new Vector3(x,   y+1, z);   d = new Vector3(x+1, y+1, z);
                break;
            case 4: // East (+X)
                a = new Vector3(x+1, y,   z+1); b = new Vector3(x+1, y,   z);
                c = new Vector3(x+1, y+1, z);   d = new Vector3(x+1, y+1, z+1);
                break;
            default: // West (-X)
                a = new Vector3(x, y,   z);     b = new Vector3(x, y,   z+1);
                c = new Vector3(x, y+1, z+1);   d = new Vector3(x, y+1, z);
                break;
        }
    }

    private static void GetFaceUVs(int atlasIndex,
        out Vector2 uv0, out Vector2 uv1, out Vector2 uv2, out Vector2 uv3)
    {
        const int ATLAS_SIZE = 16;  // 16×16 格子
        float cell = 1f / ATLAS_SIZE;
        int col = atlasIndex % ATLAS_SIZE;
        int row = atlasIndex / ATLAS_SIZE;

        float u0 = col * cell;
        float v0 = 1f - (row + 1) * cell;
        float u1 = u0 + cell;
        float v1 = v0 + cell;

        uv0 = new Vector2(u0, v0);
        uv1 = new Vector2(u1, v0);
        uv2 = new Vector2(u1, v1);
        uv3 = new Vector2(u0, v1);
    }
}
```

### 4.4 应用到 Chunk GameObject

```csharp
private void RebuildChunk(Chunk chunk)
{
    var mesh = ChunkMeshBuilder.Build(chunk, this, blockRegistry);

    var mf = chunk.ChunkObject.GetComponent<MeshFilter>()
             ?? chunk.ChunkObject.AddComponent<MeshFilter>();
    var mr = chunk.ChunkObject.GetComponent<MeshRenderer>()
             ?? chunk.ChunkObject.AddComponent<MeshRenderer>();

    // 销毁旧 Mesh 避免内存泄漏
    if (mf.sharedMesh != null) Destroy(mf.sharedMesh);

    mf.sharedMesh = mesh;
    mr.sharedMaterial = chunkMaterial;

    // MeshCollider 用于射线检测（可选，见第 8 节）
    var mc = chunk.ChunkObject.GetComponent<MeshCollider>();
    if (mc != null)
    {
        Destroy(mc.sharedMesh);
        mc.sharedMesh = mesh;
    }

    chunk.IsDirty = false;
}
```

### 4.5 Greedy Meshing（进阶优化）

上面的实现是「逐方块逐面」生成，已经够用。若帧率不够，可升级为 **Greedy Meshing**：

```
原理：同一行/列上相邻的相同纹理面合并为大矩形

Before:  10 个 grass 方块 → 10×6 = 60 个面（实际暴露可能 20 个面）
After:   合并同行暴露面 → 可能只有 4 个大矩形 → 16 个顶点

收益：顶点数减少 50~80%，Draw Call 不变
```

MVP 阶段用 4.3 的简单方案即可，性能瓶颈出现后再升级。

---

## 5. 贴图图集（Texture Atlas）

所有方块共用 **1 张贴图 + 1 个 Material**，这是批处理的关键。

### 5.1 Atlas 布局

```
blocks_atlas.png（256×256 或 512×512）
┌────┬────┬────┬─ ─ ─ 16 列
│ grass_top │ grass_side │ dirt │ stone │ ...
├────┼────┼────┼─ ─ ─
│ log_top   │ log_side   │ coal │ iron  │ ...
└────┴────┴────┴─ ─ ─
  16 行

每格 16×16 或 32×32 像素
atlasIndex = row * 16 + col
```

### 5.2 创建 Material

```
1. 导入 blocks_atlas.png
   - Filter Mode: Point (no filter)  ← 像素风格必须
   - Compression: None
   - Wrap Mode: Clamp

2. 创建 Material
   - Shader: Universal Render Pipeline/Lit
   - 或自定义 Shader 支持透明方块（树叶）
   - 关闭 Smoothness（方块不需要反光）
```

### 5.3 透明方块（树叶、水）

树叶需要看到后面的方块，有两种方案：

| 方案 | 做法 | 适用 |
|------|------|------|
| **Cutout** | Shader 设置 Alpha Clip，丢弃透明像素 | 树叶（推荐 MVP） |
| **半透明** | Render Queue 3000，真正透明混合 | 水（性能差，后期再做） |

```csharp
// 树叶 BlockDefinition
isTransparent = true;
// Material 用 URP/Lit，Surface Type = Transparent，Alpha Clipping = On
```

---

## 6. 世界生成（3D 地形）

### 6.1 高度图 + 多层填充

```csharp
public static class WorldGenerator
{
    private static float _seed;

    public static void Initialize(int seed) => _seed = seed;

    public static void Generate(Chunk chunk)
    {
        int baseX = chunk.ChunkCoord.x * Chunk.SIZE;
        int baseZ = chunk.ChunkCoord.y * Chunk.SIZE;

        for (int x = 0; x < Chunk.SIZE; x++)
        for (int z = 0; z < Chunk.SIZE; z++)
        {
            int wx = baseX + x;
            int wz = baseZ + z;

            // 多层 Perlin 噪声叠加 → 自然地形
            float height = GetTerrainHeight(wx, wz);

            for (int y = 0; y < Chunk.HEIGHT; y++)
            {
                BlockType block = GetBlockForDepth(y, height, wx, wz);
                chunk.Blocks[x, y, z] = (byte)block;
            }
        }

        // 在地表放置树木
        PlaceTrees(chunk, baseX, baseZ);
    }

    private static float GetTerrainHeight(int wx, int wz)
    {
        float nx = (wx + _seed) * 0.01f;
        float nz = (wz + _seed) * 0.01f;

        // 大尺度：山脉/平原
        float large = Mathf.PerlinNoise(nx, nz) * 30f;
        // 小尺度：细节起伏
        float small = Mathf.PerlinNoise(nx * 4f, nz * 4f) * 5f;

        return 64f + large + small;  // 基准高度 64
    }

    private static BlockType GetBlockForDepth(int y, float surface, int wx, int wz)
    {
        if (y > surface)     return BlockType.Air;
        if (y == (int)surface) return BlockType.Grass;
        if (y > surface - 4) return BlockType.Dirt;
        if (y < 5)           return BlockType.DiamondOre;  // 最底层
        if (y < 15)          return TryOre(wx, y, wz, BlockType.GoldOre, 0.003f);
        if (y < 30)          return TryOre(wx, y, wz, BlockType.IronOre, 0.01f);
        if (y < 40)          return TryOre(wx, y, wz, BlockType.CoalOre, 0.02f);
        return BlockType.Stone;
    }

    private static BlockType TryOre(int wx, int y, int wz, BlockType ore, float chance)
    {
        // 3D 噪声决定矿石分布
        float n = Mathf.PerlinNoise(wx * 0.1f + y * 0.05f, wz * 0.1f);
        return n < chance ? ore : BlockType.Stone;
    }
}
```

### 6.2 树木生成

```csharp
private static void PlaceTrees(Chunk chunk, int baseX, int baseZ)
{
    var rng = new System.Random(baseX * 1000 + baseZ);

    for (int x = 2; x < Chunk.SIZE - 2; x++)
    for (int z = 2; z < Chunk.SIZE - 2; z++)
    {
        if (rng.NextDouble() > 0.02) continue;  // 2% 概率

        int surfaceY = FindSurfaceY(chunk, x, z);
        if (surfaceY < 0) continue;

        int height = rng.Next(4, 7);
        // 树干
        for (int dy = 1; dy <= height; dy++)
            chunk.SetBlock(x, surfaceY + dy, z, BlockType.Log);

        // 树冠（简单 3×3×2 盒子）
        for (int dx = -2; dx <= 2; dx++)
        for (int dz = -2; dz <= 2; dz++)
        for (int dy = height - 1; dy <= height + 2; dy++)
        {
            if (Mathf.Abs(dx) == 2 && Mathf.Abs(dz) == 2) continue;
            int lx = x + dx, ly = surfaceY + dy, lz = z + dz;
            if (chunk.GetBlock(lx, ly, lz) == BlockType.Air)
                chunk.SetBlock(lx, ly, lz, BlockType.Leaves);
        }
    }
}
```

---

## 7. 玩家 3D 控制器与相机

### 7.1 CharacterController 移动

```csharp
[RequireComponent(typeof(CharacterController))]
public class PlayerController : MonoBehaviour
{
    [SerializeField] private float moveSpeed = 5f;
    [SerializeField] private float jumpHeight = 1.5f;
    [SerializeField] private float gravity = -20f;

    private CharacterController _cc;
    private Vector3 _velocity;
    private PlayerInput _input;

    private void Awake()
    {
        _cc = GetComponent<CharacterController>();
        _cc.height = 1.8f;
        _cc.radius = 0.3f;
        _cc.center = new Vector3(0, 0.9f, 0);
    }

    private void Update()
    {
        // 读取 Input System
        Vector2 move = _input.actions["Move"].ReadValue<Vector2>();

        // 相对相机方向移动
        Vector3 camForward = Camera.main.transform.forward;
        Vector3 camRight   = Camera.main.transform.right;
        camForward.y = 0; camRight.y = 0;
        camForward.Normalize(); camRight.Normalize();

        Vector3 direction = camForward * move.y + camRight * move.x;
        _cc.Move(direction * moveSpeed * Time.deltaTime);

        // 跳跃
        if (_cc.isGrounded)
        {
            _velocity.y = -2f;
            if (_input.actions["Jump"].WasPressedThisFrame())
                _velocity.y = Mathf.Sqrt(jumpHeight * -2f * gravity);
        }
        _velocity.y += gravity * Time.deltaTime;
        _cc.Move(_velocity * Time.deltaTime);
    }
}
```

### 7.2 第三人称相机（Cinemachine）

```
Hierarchy:
  Player
  └── CameraTarget (空物体，Y = 1.6)

  CM vcam (Cinemachine Virtual Camera)
  ├── Follow  → CameraTarget
  ├── Look At → CameraTarget
  └── Body: 3rd Person Follow
      ├── Camera Distance: 5
      ├── Shoulder Offset: (0.5, 0, 0)
      └── Damping: 0.1
```

```csharp
public class CameraController : MonoBehaviour
{
    [SerializeField] private Transform cameraTarget;
    [SerializeField] private float sensitivity = 2f;

    private float _pitch;
    private float _yaw;

    private void Update()
    {
        Vector2 look = Mouse.current.delta.ReadValue() * sensitivity * Time.deltaTime;
        _yaw   += look.x;
        _pitch -= look.y;
        _pitch  = Mathf.Clamp(_pitch, -30f, 60f);

        cameraTarget.rotation = Quaternion.Euler(_pitch, _yaw, 0);
    }
}
```

### 7.3 第一/第三人称切换

```csharp
public void SetFirstPerson(bool enabled)
{
    var vcam = GetComponent<CinemachineVirtualCamera>();
    var thirdPerson = vcam.GetCinemachineComponent<Cinemachine3rdPersonFollow>();
    thirdPerson.CameraDistance = enabled ? 0f : 5f;
}
```

---

## 8. 方块交互（射线检测）

**不要用 MeshCollider 做交互**（Mesh 重建开销大）。改用**数学射线 → 方块网格**：

### 8.1 DDA 射线算法

```csharp
public class BlockInteractor : MonoBehaviour
{
    [SerializeField] private WorldManager world;
    [SerializeField] private float reachDistance = 5f;
    [SerializeField] private LayerMask groundMask;

    private void Update()
    {
        if (TryRaycastBlock(out var hitBlock, out var placePos))
        {
            // 高亮目标方块（可选：放置一个半透明 Cube）
            HighlightBlock(hitBlock);

            if (Mouse.current.leftButton.wasPressedThisFrame)
                BreakBlock(hitBlock);

            if (Mouse.current.rightButton.wasPressedThisFrame)
                PlaceBlock(placePos);
        }
    }

    // 3D DDA 射线遍历方块网格
    private bool TryRaycastBlock(out Vector3Int hitPos, out Vector3Int placePos)
    {
        hitPos = default;
        placePos = default;

        Vector3 origin = Camera.main.transform.position;
        Vector3 dir = Camera.main.transform.forward;

        int x = Mathf.FloorToInt(origin.x);
        int y = Mathf.FloorToInt(origin.y);
        int z = Mathf.FloorToInt(origin.z);

        int stepX = dir.x >= 0 ? 1 : -1;
        int stepY = dir.y >= 0 ? 1 : -1;
        int stepZ = dir.z >= 0 ? 1 : -1;

        float tMaxX = IntBound(origin.x, dir.x);
        float tMaxY = IntBound(origin.y, dir.y);
        float tMaxZ = IntBound(origin.z, dir.z);

        float tDeltaX = dir.x == 0 ? float.MaxValue : Mathf.Abs(1f / dir.x);
        float tDeltaY = dir.y == 0 ? float.MaxValue : Mathf.Abs(1f / dir.y);
        float tDeltaZ = dir.z == 0 ? float.MaxValue : Mathf.Abs(1f / dir.z);

        Vector3Int lastAir = new(x, y, z);
        float dist = 0;

        for (int i = 0; i < 100 && dist < reachDistance; i++)
        {
            var block = world.GetBlockAt(x, y, z);
            if (block != BlockType.Air && world.BlockRegistry.IsSolid(block))
            {
                hitPos = new Vector3Int(x, y, z);
                placePos = lastAir;
                return true;
            }

            lastAir = new Vector3Int(x, y, z);

            if (tMaxX < tMaxY && tMaxX < tMaxZ)
            {
                x += stepX; dist = tMaxX; tMaxX += tDeltaX;
            }
            else if (tMaxY < tMaxZ)
            {
                y += stepY; dist = tMaxY; tMaxY += tDeltaY;
            }
            else
            {
                z += stepZ; dist = tMaxZ; tMaxZ += tDeltaZ;
            }
        }
        return false;
    }

    private static float IntBound(float s, float ds)
    {
        if (ds == 0) return float.MaxValue;
        float ws = ds > 0 ? Mathf.Ceil(s) - s : s - Mathf.Floor(s);
        return ws / Mathf.Abs(ds);
    }

    private void BreakBlock(Vector3Int pos)
    {
        var type = world.GetBlockAt(pos.x, pos.y, pos.z);
        var def = world.BlockRegistry.Get(type);

        world.SetBlockAt(pos.x, pos.y, pos.z, BlockType.Air);

        // 掉落物品（后续接 InventorySystem）
        if (def?.dropItem != null)
            DropItem(def.dropItem, pos);
    }

    private void PlaceBlock(Vector3Int pos)
    {
        // 检查不与玩家碰撞体重叠
        if (IsInsidePlayer(pos)) return;

        var heldBlock = GetHeldBlockType();  // 从快捷栏读取
        world.SetBlockAt(pos.x, pos.y, pos.z, heldBlock);
    }
}
```

### 8.2 挖掘进度

```csharp
public class BlockBreakProgress : MonoBehaviour
{
    private Vector3Int? _targetBlock;
    private float _progress;
    private BlockDefinition _currentDef;

    public void UpdateProgress(Vector3Int? target, BlockDefinition def, float toolMultiplier)
    {
        if (target != _targetBlock)
        {
            _targetBlock = target;
            _progress = 0;
            _currentDef = def;
        }

        if (target == null || def == null) return;

        _progress += Time.deltaTime * toolMultiplier / def.hardness;

        // 更新 UI 进度条（0~1）
        BreakUI.SetProgress(_progress);

        if (_progress >= 1f)
        {
            world.SetBlockAt(target.Value.x, target.Value.y, target.Value.z, BlockType.Air);
            _progress = 0;
        }
    }
}
```

---

## 9. URP 渲染与光照

### 9.1 白天 / 黑夜光照切换

```csharp
public class DayNightCycle : MonoBehaviour
{
    [SerializeField] private Light sunLight;
    [SerializeField] private float dayDuration = 1800f;

    public float TimeOfDay { get; private set; }  // 0~1
    public bool IsNight => TimeOfDay > 0.5f;

    private void Update()
    {
        TimeOfDay += Time.deltaTime / dayDuration;
        if (TimeOfDay > 1f) TimeOfDay -= 1f;

        // 太阳旋转（0=日出, 0.25=正午, 0.5=日落, 0.75=午夜）
        float sunAngle = TimeOfDay * 360f - 90f;
        sunLight.transform.rotation = Quaternion.Euler(sunAngle, 170f, 0);

        // 光照强度曲线
        float intensity = IsNight ? 0.05f : Mathf.Clamp01(
            Vector3.Dot(sunLight.transform.forward, Vector3.down)) * 1.2f;
        sunLight.intensity = intensity;

        // 环境光
        RenderSettings.ambientIntensity = IsNight ? 0.3f : 1f;
    }
}
```

### 9.2 黑夜视野限制（Vignette 后处理）

```
Global Volume (Game 场景)
└── Profile
    └── Vignette
        ├── Intensity: 0（白天）→ 0.65（黑夜）
        ├── Smoothness: 0.4
        └── Color: 黑色
```

```csharp
public class DarknessEffect : MonoBehaviour
{
    [SerializeField] private Volume globalVolume;
    private Vignette _vignette;

    private void Start()
    {
        globalVolume.profile.TryGet(out _vignette);
    }

    public void SetNightLevel(float level)  // 0=白天, 1=完全黑夜
    {
        _vignette.intensity.Override(Mathf.Lerp(0f, 0.65f, level));
        _vignette.smoothness.Override(Mathf.Lerp(0.2f, 0.5f, level));
    }
}
```

### 9.3 篝火 Point Light

```csharp
public class Campfire : MonoBehaviour
{
    [SerializeField] private float lightRadius = 8f;
    [SerializeField] private Light pointLight;
    [SerializeField] private ParticleSystem fireParticles;

    private void Start()
    {
        pointLight.type = LightType.Point;
        pointLight.range = lightRadius;
        pointLight.intensity = 2f;
        pointLight.color = new Color(1f, 0.6f, 0.2f);
    }

    // 检测玩家是否在照明范围内
    public bool IsPlayerInRange(Vector3 playerPos)
        => Vector3.Distance(transform.position, playerPos) <= lightRadius;
}
```

---

## 10. 性能优化

### 10.1 目标与瓶颈

| 平台 | 目标帧率 | 主要瓶颈 |
|------|----------|----------|
| PC 调试 | 60 FPS | Mesh 重建 |
| Android 中端 | 30 FPS | Draw Call + Mesh 重建 |

### 10.2 优化清单

| 优化 | 做法 | 预期收益 |
|------|------|----------|
| **暴露面剔除** | 被挡 face 不生成 | 顶点 -70% |
| **分帧重建** | 每帧最多重建 2 个 Dirty Chunk | 消除卡顿 |
| **Greedy Meshing** | 合并相邻同材质面 | 顶点 -50% |
| **Texture Atlas** | 1 Material 渲染所有方块 | Draw Call 最低 |
| **区块卸载** | 远离玩家的 Chunk Destroy | 内存稳定 |
| **对象池** | 掉落物/粒子复用 | GC 减少 |
| **Jobs + Burst** | Mesh 生成放 Job System | 重建速度 ×3~5 |
| **遮挡剔除** | Unity Occlusion Culling（静态） | GPU 负载 -20% |

### 10.3 Jobs System 升级路径（性能不够时）

```csharp
// 将 ChunkMeshBuilder 改为 IJob 在后台线程执行
[BurstCompile]
public struct BuildMeshJob : IJob
{
    [ReadOnly] public NativeArray<byte> blocks;
    public NativeList<Vector3> vertices;
    public NativeList<int> triangles;
    // ...
    public void Execute() { /* 同上逻辑 */ }
}
```

---

## 11. 分步实施顺序

按以下顺序逐步实现，每步完成后可运行验证：

### Step 1：空方块世界（1 周）

```
✅ 创建 Unity URP 项目
✅ 实现 Chunk 数据结构
✅ 实现 ChunkMeshBuilder（只生成一个平面 Platform 测试）
✅ 相机自由飞行（先用 SimpleCameraController 调试）
```

**验证：** 场景中能看到一个 16×16 的草方块平台。

### Step 2：世界生成 + 区块加载（1 周）

```
✅ WorldGenerator 高度图
✅ WorldManager 动态加载/卸载
✅ 玩家出生在地表
```

**验证：** 走动时新区块出现，远处区块消失，地形有起伏和树木。

### Step 3：玩家移动 + 相机（3 天）

```
✅ CharacterController 移动
✅ Cinemachine 第三人称相机
✅ 鼠标/触屏控制视角
```

**验证：** 玩家能在 3D 地形上跑跳，相机跟随。

### Step 4：挖方块 + 放方块（3 天）

```
✅ DDA 射线检测
✅ 左键破坏 → SetBlock(Air) → 重建 Mesh
✅ 右键放置 → SetBlock → 重建 Mesh
✅ 区块边界修改时标记相邻 Chunk Dirty
```

**验证：** 能挖洞、堆方块，修改实时可见。

### Step 5：贴图 Atlas + 多种方块（3 天）

```
✅ 制作 blocks_atlas.png
✅ BlockDefinition ScriptableObject
✅ 多种方块（石头、原木、矿石）正确显示贴图
```

**验证：** 不同方块显示不同贴图，草方块顶/侧不同。

### Step 6：昼夜光照（3 天）

```
✅ DayNightCycle 太阳旋转
✅ 环境光强度变化
✅ Vignette 黑夜效果
✅ 篝火 Point Light
```

**验证：** 30 分钟周期内看到白天→黑夜过渡，篝火照亮周围。

### Step 7：性能优化（1 周）

```
✅ 分帧 Mesh 重建
✅ 区块卸载
✅ Android 真机测试 ≥ 30 FPS
✅ （可选）Greedy Meshing / Jobs
```

---

## 附录：常见问题

### Q: 方块放置后 Mesh 没更新？

检查：
1. `SetBlock` 后是否设置了 `chunk.IsDirty = true`
2. 是否在区块边界（需同时标记相邻 Chunk Dirty）
3. `RebuildDirtyChunks` 是否在 Update 中被调用

### Q: 方块贴图显示错误/模糊？

检查：
1. 贴图 Filter Mode 是否为 **Point**
2. UV 计算中 `ATLAS_SIZE` 是否与实际 Atlas 列数一致
3. Material 是否使用了正确的 Atlas 贴图

### Q: 玩家穿过方块？

CharacterController 只能碰撞 **Collider**。两种方案：
- **方案 A（简单）：** 给 Chunk 加 MeshCollider，每次重建 Mesh 时同步更新 Collider
- **方案 B（推荐）：** 单独维护简化的碰撞体（只给暴露面加 BoxCollider），或自定义碰撞检测

### Q: Android 上帧率低？

1. 减小 `VIEW_DISTANCE`（4 → 3）
2. 启用分帧重建（每帧 1 个 Chunk）
3. 关闭实时阴影（`sunLight.shadows = LightShadows.None`）
4. 使用 Greedy Meshing 或 Jobs System

### Q: 怎么调试 Mesh 生成？

```csharp
// 在 Scene 视图绘制线框
private void OnDrawGizmos()
{
    Gizmos.color = Color.green;
    Gizmos.DrawWireCube(transform.position + Vector3.one * 8, Vector3.one * 16);
}
```

或在 Chunk 上挂 `MeshFilter`，在 Inspector 中直接查看 Mesh 顶点数。
