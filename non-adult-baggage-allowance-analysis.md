# 非成人旅客行李额分析 (Non-Adult Baggage Allowance Analysis)

## 问题 (Question)

> 入参存在非成人时，返回的结果中非成人节点就一定有行李额吗？
>
> When non-adult passengers exist in the input parameters, do the non-adult nodes in the returned results always have baggage allowance?

## 结论 (Conclusion)

**不一定。** 入参存在非成人旅客时，返回结果中非成人节点**不一定**包含行李额信息。

**Not necessarily.** When non-adult passengers are present in the input, the non-adult nodes in the response may **not always** contain baggage allowance information.

## 详细分析 (Detailed Analysis)

### 1. 旅客类型定义 (Passenger Type Definitions)

| 代码 (Code) | 类型 (Type) | 说明 (Description) |
|---|---|---|
| ADT | 成人 (Adult) | 12岁及以上 |
| CHD / CNN | 儿童 (Child) | 2-11岁 |
| INF | 婴儿 (Infant) | 0-2岁 |

### 2. 非成人行李额可能缺失的场景 (Scenarios Where Non-Adult Baggage May Be Missing)

#### 场景一：航司不提供婴儿行李额 (Airline doesn't provide infant baggage)
- 很多航司对婴儿旅客（INF）不提供免费托运行李额
- 搜索结果中婴儿节点的 `baggageAllowance` 可能为 `null` 或空列表

#### 场景二：供应商/GDS未返回非成人行李信息 (Supplier/GDS doesn't return non-adult baggage info)
- 部分GDS或供应商API只返回成人的行李额信息
- 非成人的行李额可能需要通过额外接口或规则推算

#### 场景三：运价规则中无非成人行李条款 (Fare rules don't include non-adult baggage terms)
- 某些特价运价可能没有明确的非成人行李规则
- 此时非成人节点的行李额信息可能缺失

#### 场景四：航线/舱位限制 (Route/cabin restrictions)
- 某些航线或舱位对非成人行李有特殊限制
- 部分低成本航司（LCC）不为任何旅客提供免费行李额

#### 场景五：数据源不完整 (Incomplete data source)
- 缓存数据可能仅包含成人行李信息
- 实时查询失败时降级数据可能缺少非成人行李额

### 3. 各旅客类型行李额对比 (Baggage Allowance by Passenger Type)

```
成人 (ADT):  通常有明确的行李额 → 高可靠性
儿童 (CHD):  大多数情况与成人相同 → 中高可靠性
婴儿 (INF):  经常没有或额度很小 → 低可靠性
```

### 4. 常见航司行李额规则 (Common Airline Baggage Rules)

| 航司类型 | 成人 (ADT) | 儿童 (CHD) | 婴儿 (INF) |
|---|---|---|---|
| 全服务航司 (FSC) | 20-30kg | 与成人相同 | 10kg或无 |
| 低成本航司 (LCC) | 可能无免费额 | 可能无免费额 | 无 |
| 国内航线 | 20kg | 50%成人额度 | 无免费托运 |

## 建议处理方案 (Recommended Handling)

### 1. 防御性编程 (Defensive Programming)
对非成人节点的行李额做空值判断，不能假设一定存在。

```java
// 错误示范 - 直接访问可能NPE
int baggageWeight = nonAdultSegment.getBaggageAllowance().getWeight();

// 正确示范 - 防御性判断
BaggageAllowance baggage = nonAdultSegment.getBaggageAllowance();
if (baggage != null && baggage.getWeight() != null) {
    int baggageWeight = baggage.getWeight();
    // 处理行李额逻辑
} else {
    // 行李额缺失的降级处理
    log.warn("Non-adult baggage allowance missing for segment: {}", segmentId);
}
```

### 2. 行李额降级策略 (Fallback Strategy)
当非成人行李额缺失时：

```
优先级1: 使用供应商返回的非成人行李额
优先级2: 根据航司规则推算（儿童通常与成人相同）
优先级3: 使用成人行李额作为默认值（仅限儿童）
优先级4: 标记为"行李额待确认"
```

### 3. 日志与监控 (Logging & Monitoring)
- 记录非成人行李额缺失的频率
- 按航司/航线维度统计缺失率
- 设置告警阈值，缺失率过高时及时排查

## 代码层面检查点 (Code-Level Checkpoints)

在 `internalsearch7` 中需关注以下环节：

1. **请求构建阶段**: 确认非成人旅客类型正确传递给供应商
2. **响应解析阶段**: 解析供应商响应时，对非成人行李额做空值处理
3. **结果聚合阶段**: 合并多个供应商结果时，确保非成人行李额不被丢失
4. **缓存阶段**: 缓存数据时确保包含非成人行李额字段
5. **返回阶段**: 返回给调用方前，对非成人行李额缺失情况做适当处理或标记
