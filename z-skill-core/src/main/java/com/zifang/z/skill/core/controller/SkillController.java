package com.zifang.z.skill.core.controller;

import com.zifang.z.meta.api.annotation.BizApi;
import com.zifang.z.meta.api.annotation.BizField;
import com.zifang.z.meta.api.annotation.BizParam;
import com.zifang.z.skill.api.dto.AggregateReportDto;
import com.zifang.z.skill.api.dto.SkillDto;
import com.zifang.z.skill.api.dto.SkillInstallDto;
import com.zifang.z.skill.api.dto.SkillSearchResultDto;
import com.zifang.z.skill.api.dto.SkillSourceDto;
import com.zifang.z.skill.api.exception.SkillException;
import com.zifang.z.skill.core.aggregate.SkillAggregator;
import com.zifang.z.skill.core.content.SkillContentReader;
import com.zifang.z.skill.core.publish.SkillPublishService;
import com.zifang.z.skill.core.registry.SkillRegistry;
import com.zifang.z.skill.core.search.SkillSearchEngine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.zifang.util.core.lang.StringUtil;

/**
 * Skill Marketplace REST — 面向 z-opc 前端/自家客户端的那套接口.
 *
 * <p>端点:
 * <ul>
 *   <li>{@code GET /skill/search} — 关键词检索 + 分类/标签/来源/格式/风险分面 + 分页排序</li>
 *   <li>{@code GET /skill/list} / {@code /skill/installed} — 目录与"我的安装"</li>
 *   <li>{@code GET /skill/categories|tags|sources|stats|updates} — 目录侧信息</li>
 *   <li>{@code GET /skill/{id}} 与 {@code GET /skill/detail?id=} — 详情(后者支持带 / 的限定 id)</li>
 *   <li>{@code GET /skill/{id}/content} — SKILL.md 正文与随包文件预览</li>
 *   <li>{@code POST /skill/install} / {@code DELETE /skill/uninstall/{id}} / {@code POST /skill/refresh}</li>
 *   <li>{@code POST /skill/publish} — 写出并发布（发布目录是市场的一个来源 ⇒ 刷新即可检索到）</li>
 *   <li>{@code GET /skill/download?id=} — 拿下来（取完整文件包）</li>
 *   <li>{@code POST /skill/install-files} — 装到本机技能目录（落盘, 装完即被 agent 运行时吃到）</li>
 * </ul>
 */
@RestController
@RequestMapping("/skill")
public class SkillController {

    private static final Logger log = LoggerFactory.getLogger(SkillController.class);

    private final SkillRegistry registry;
    private final SkillSearchEngine search;
    private final SkillAggregator aggregator;
    private final SkillContentReader contentReader;
    private final SkillPublishService publishService;

    public SkillController(SkillRegistry registry, SkillSearchEngine search, SkillAggregator aggregator,
                           SkillContentReader contentReader) {
        this(registry, search, aggregator, contentReader, null);
    }

    @Autowired
    public SkillController(SkillRegistry registry, SkillSearchEngine search, SkillAggregator aggregator,
                           SkillContentReader contentReader, SkillPublishService publishService) {
        this.registry = registry;
        this.search = search;
        this.aggregator = aggregator;
        this.contentReader = contentReader;
        this.publishService = publishService;
    }

    @GetMapping("/search")
    @BizApi(summary = "search", description = "", tags = { "z-skill" })
    public SkillSearchResultDto search(@RequestParam(required = false) @BizParam(name = "q", type = BizField.FieldType.STRING, description = "", position = BizParam.Position.QUERY) String q,
                                       @RequestParam(required = false)
                                       @BizParam(name = "category", type = BizField.FieldType.STRING, description = "", position = BizParam.Position.QUERY) String category,
                                       @RequestParam(required = false)
                                       @BizParam(name = "tag", type = BizField.FieldType.STRING, description = "", position = BizParam.Position.QUERY) String tag,
                                       @RequestParam(required = false)
                                       @BizParam(name = "source", type = BizField.FieldType.STRING, description = "", position = BizParam.Position.QUERY) String source,
                                       @RequestParam(required = false)
                                       @BizParam(name = "format", type = BizField.FieldType.STRING, description = "", position = BizParam.Position.QUERY) String format,
                                       @RequestParam(required = false)
                                       @BizParam(name = "risk", type = BizField.FieldType.STRING, description = "", position = BizParam.Position.QUERY) String risk,
                                       @RequestParam(required = false)
                                       @BizParam(name = "installed", type = BizField.FieldType.BOOLEAN, description = "", position = BizParam.Position.QUERY) Boolean installed,
                                       @RequestParam(required = false, defaultValue = "relevance")
                                       @BizParam(name = "sort", type = BizField.FieldType.STRING, description = "", position = BizParam.Position.QUERY) String sort,
                                       @RequestParam(required = false, defaultValue = "0")
                                       @BizParam(name = "page", type = BizField.FieldType.INTEGER, description = "", position = BizParam.Position.QUERY) int page,
                                       @RequestParam(required = false, defaultValue = "20")
                                       @BizParam(name = "perPage", type = BizField.FieldType.INTEGER, description = "", position = BizParam.Position.QUERY) int perPage) {
        SkillSearchEngine.Query query = new SkillSearchEngine.Query()
                .q(q).category(category).tag(tag).source(source).format(format).sort(sort).page(page).perPage(perPage);
        query.riskLevel = risk;
        query.installedOnly = installed;
        return PublicSurface.search(search.search(query));
    }

    @GetMapping("/list")
    @BizApi(summary = "list", description = "", tags = { "z-skill" })
    public Map<String, Object> list(@RequestParam(required = false) @BizParam(name = "category", type = BizField.FieldType.STRING, description = "", position = BizParam.Position.QUERY) String category,
                                    @RequestParam(required = false)
                                    @BizParam(name = "tag", type = BizField.FieldType.STRING, description = "", position = BizParam.Position.QUERY) String tag,
                                    @RequestParam(required = false)
                                    @BizParam(name = "source", type = BizField.FieldType.STRING, description = "", position = BizParam.Position.QUERY) String source) {
        SkillSearchEngine.Query query = new SkillSearchEngine.Query();
        query.category = category;
        query.tag = tag;
        query.source = source;
        query.sort = "name";
        List<SkillDto> skills = PublicSurface.skills(search.filter(query));
        Map<String, Object> resp = new LinkedHashMap<String, Object>();
        resp.put("skills", skills);
        resp.put("total", skills.size());
        return resp;
    }

    @GetMapping("/installed")
    @BizApi(summary = "installed", description = "", tags = { "z-skill" })
    public Map<String, Object> installed() {
        List<SkillDto> skills = PublicSurface.skills(registry.installedSkills());
        Map<String, Object> resp = new LinkedHashMap<String, Object>();
        resp.put("skills", skills);
        resp.put("total", skills.size());
        resp.put("records", PublicSurface.installs(registry.installRecords()));
        resp.put("dangling", registry.danglingInstalls());
        return resp;
    }

    @GetMapping("/categories")
    @BizApi(summary = "categories", description = "", tags = { "z-skill" })
    public Map<String, Object> categories() {
        Map<String, Object> resp = new LinkedHashMap<String, Object>();
        resp.put("categories", search.categoryCounts());
        resp.put("tags", search.tagCounts());
        return resp;
    }

    @GetMapping("/sources")
    @BizApi(summary = "sources", description = "", tags = { "z-skill" })
    public List<SkillSourceDto> sources() {
        return PublicSurface.sources(registry.getSources());
    }

    @GetMapping("/stats")
    @BizApi(summary = "stats", description = "", tags = { "z-skill" })
    public Map<String, Object> stats() {
        AggregateReportDto report = registry.getLastReport();
        Map<String, Integer> riskDist = new LinkedHashMap<String, Integer>();
        Map<String, Integer> sourceDist = new LinkedHashMap<String, Integer>();
        for (SkillDto dto : registry.snapshot().values()) {
            bump(riskDist, dto.getRiskLevel());
            bump(sourceDist, dto.getSource());
        }
        Map<String, Object> resp = new LinkedHashMap<String, Object>();
        resp.put("platform", "z-skill");
        resp.put("skillCount", registry.skillCount());
        resp.put("installedCount", registry.installedCount());
        resp.put("categoryCount", search.listCategories().size());
        resp.put("sourceCount", registry.getSources().size());
        resp.put("riskDistribution", riskDist);
        resp.put("sourceDistribution", sourceDist);
        resp.put("recentlyAdded", registry.getAdded());
        resp.put("upstreamChanged", registry.getChanged());
        resp.put("upstreamRemoved", registry.getRemoved());
        resp.put("danglingInstalls", registry.danglingInstalls());
        if (report != null) {
            resp.put("lastAggregate", PublicSurface.report(report));
        }
        return resp;
    }

    /** 上游漂移: 同名 skill 内容 hash 变了的条目. */
    @GetMapping("/updates")
    @BizApi(summary = "上游漂移: 同名 skill 内容 hash 变了的条目", description = "上游漂移: 同名 skill 内容 hash 变了的条目.", tags = { "z-skill" })
    public Map<String, Object> updates() {
        List<SkillDto> changed = new ArrayList<SkillDto>();
        for (String id : registry.getChanged()) {
            registry.get(id).ifPresent(changed::add);
        }
        Map<String, Object> resp = new LinkedHashMap<String, Object>();
        resp.put("changed", PublicSurface.skills(changed));
        resp.put("added", registry.getAdded());
        resp.put("removed", registry.getRemoved());
        return resp;
    }

    @GetMapping("/detail")
    @BizApi(summary = "detailById", description = "", tags = { "z-skill" })
    public Map<String, Object> detailById(@RequestParam("id") @BizParam(name = "id", type = BizField.FieldType.STRING, description = "", position = BizParam.Position.QUERY) String id) {
        return detail(id);
    }

    @GetMapping("/{id}")
    @BizApi(summary = "detail", description = "", tags = { "z-skill" })
    public Map<String, Object> detail(@PathVariable("id") @BizParam(name = "id", type = BizField.FieldType.STRING, description = "", position = BizParam.Position.PATH) String id) {
        SkillDto dto = registry.require(id);
        SkillContentReader.Content content = contentReader.readMain(dto);
        Map<String, Object> resp = new LinkedHashMap<String, Object>();
        // 沙箱读取要真路径, 所以先按全量 dto 取内容, 再把 dto 里的本机来源地址抹掉发出去
        resp.put("skill", PublicSurface.skill(dto));
        resp.put("files", contentReader.fileTree(dto));
        resp.put("contentAvailable", content.available);
        resp.put("frontmatter", dto.getMetadata());
        if (!content.available) resp.put("contentReason", content.reason);
        registry.getInstallRecord(dto.getId())
                .ifPresent(rec -> resp.put("install", PublicSurface.install(rec)));
        return resp;
    }

    /**
     * 正文预览的查询串形. 与上面 {@code /skill/detail} 同一个理由: 聚合来的 id 长成 source/slug,
     * 而 Tomcat 默认拒收路径段里的 %2F(实测 400, 到不了 Spring), 不编码又会被切成多段(404),
     * 所以路径变量那条形同虚设 —— 内容预览是详情页的主功能, 不能只对一半的条目可用.
     */
    @GetMapping("/content")
    @BizApi(summary = "正文预览的查询串形. 与上面 /skill/detail 同一个理由: 聚合来的 id 长成 source/slug", description = "正文预览的查询串形. 与上面 /skill/detail 同一个理由: 聚合来的 id 长成 source/slug, 而 Tomcat 默认拒收路径段里的 %2F(实测 400, 到不了 Spring), 不编码又会被切成多段(404), 所以路径变量那条形同虚设 —— 内容预览是详情页的主功能, 不能只对一半的条目可用.", tags = { "z-skill" })
    public Map<String, Object> contentById(@RequestParam("id") @BizParam(name = "id", type = BizField.FieldType.STRING, description = "", position = BizParam.Position.QUERY) String id,
                                          @RequestParam(value = "file", required = false)
                                          @BizParam(name = "file", type = BizField.FieldType.STRING, description = "", position = BizParam.Position.QUERY) String file) {
        return content(id, file);
    }

    @GetMapping("/{id}/content")
    @BizApi(summary = "content", description = "", tags = { "z-skill" })
    public Map<String, Object> content(@PathVariable("id") @BizParam(name = "id", type = BizField.FieldType.STRING, description = "", position = BizParam.Position.PATH) String id,
                                      @RequestParam(value = "file", required = false)
                                      @BizParam(name = "file", type = BizField.FieldType.STRING, description = "", position = BizParam.Position.QUERY) String file) {
        SkillDto dto = registry.require(id);
        SkillContentReader.Content c = file == null ? contentReader.readMain(dto) : contentReader.readResource(dto, file);
        Map<String, Object> resp = new LinkedHashMap<String, Object>();
        resp.put("id", dto.getId());
        resp.put("path", c.path);
        resp.put("available", c.available);
        resp.put("content", c.text);
        if (c.reason != null) resp.put("reason", c.reason);
        return resp;
    }

    @PostMapping("/install")
    @BizApi(summary = "install", description = "", tags = { "z-skill" })
    public SkillInstallDto install(@RequestBody(required = false) @BizParam(name = "body", type = BizField.FieldType.JSON, description = "", position = BizParam.Position.BODY) Map<String, Object> body) {
        if (body == null || (body.get("id") == null && body.get("name") == null)) {
            throw SkillException.badRequest("需要 id 或 name 字段");
        }
        String id = text(body.get("id") != null ? body.get("id") : body.get("name"));
        String installedBy = body.get("installedBy") != null ? text(body.get("installedBy")) : "system";
        String channel = body.get("source") != null ? text(body.get("source"))
                : (body.get("channel") != null ? text(body.get("channel")) : "marketplace");
        // 安装记录原样回显 = 把 origin 那条 file:///Users/... 发给没鉴权的端口.
        // 实测(2026-09-25): 公共面每个出口都过了 PublicSurface, 只有这一个"写出口"漏了 ——
        // 它不在 GET 清单里, 也不在页面 fetch 的路径清单里.
        SkillInstallDto rec = registry.install(id, installedBy, channel);
        // 「装上能用」的那一半: 复制到安装目录（agent 运行时的 skill 根）.
        // ⚠ 失败**不**让安装失败: 安装记录才是市场侧的真相, 落盘失败要能单独看到/重试 ⇒ 走 /skill/install-files.
        if (publishService != null) {
            try {
                publishService.installToDisk(rec.getSkillId());
            } catch (RuntimeException e) {
                log.warn("z-skill: 安装记录已建, 但落盘到安装目录失败 id={}: {}", rec.getSkillId(), e.toString());
            }
        }
        return PublicSurface.install(rec);
    }

    /**
     * 「拿下来」—— 取一个 skill 的完整文件包（主文件 + 随包文件）.
     *
     * <p>这是前端曾经写过、但后端<b>从未存在过</b>的那个 {@code /skill/download}:
     * 没有它, 市场就只有"看"没有"拿", 换台机器/换个 agent 就用不上.
     */
    @GetMapping("/download")
    @BizApi(summary = "「拿下来」—— 取一个 skill 的完整文件包（主文件 + 随包文件）", description = "「拿下来」—— 取一个 skill 的完整文件包（主文件 + 随包文件）. 这是前端曾经写过、但后端 从未存在过 的那个 /skill/download: 没有它, 市场就只有\"看\"没有\"拿\", 换台机器/换个 agent 就用不上.", tags = { "z-skill" })
    public Map<String, Object> download(@RequestParam("id") @BizParam(name = "id", type = BizField.FieldType.STRING, description = "", position = BizParam.Position.QUERY) String id) {
        return publishServiceOrFail().download(id);
    }

    /**
     * 「装上能用」—— 把 skill 的文件复制到安装目录（agent 运行时的 skill 根）.
     *
     * <p>与 {@code POST /skill/install} 的分工: install 只登记安装记录（市场侧状态）,
     * install-files 才真正落盘 ⇒ 两者分开, 落盘失败可单独重试, 也不必改 install 的响应契约.
     */
    @PostMapping("/install-files")
    @BizApi(summary = "「装上能用」—— 把 skill 的文件复制到安装目录（agent 运行时的 skill 根）", description = "「装上能用」—— 把 skill 的文件复制到安装目录（agent 运行时的 skill 根）. 与 POST /skill/install 的分工: install 只登记安装记录（市场侧状态）, install-files 才真正落盘 ⇒ 两者分开, 落盘失败可单独重试, 也不必改 install 的响应契约.", tags = { "z-skill" })
    public Map<String, Object> installFiles(@RequestBody(required = false) @BizParam(name = "body", type = BizField.FieldType.JSON, description = "", position = BizParam.Position.BODY) Map<String, Object> body) {
        if (body == null || body.get("id") == null) {
            throw SkillException.badRequest("需要 id 字段");
        }
        return publishServiceOrFail().installToDisk(text(body.get("id")));
    }

    /**
     * 「写出并发布」—— 把自己写的 skill 落进发布目录（发布目录是市场的一个来源 ⇒ 刷新即可检索到）.
     */
    @PostMapping("/publish")
    @BizApi(summary = "「写出并发布」—— 把自己写的 skill 落进发布目录（发布目录是市场的一个来源 ⇒ 刷新即可检索到）", description = "「写出并发布」—— 把自己写的 skill 落进发布目录（发布目录是市场的一个来源 ⇒ 刷新即可检索到）.", tags = { "z-skill" })
    public Map<String, Object> publish(@RequestBody(required = false) @BizParam(name = "body", type = BizField.FieldType.JSON, description = "", position = BizParam.Position.BODY) Map<String, Object> body) {
        return publishServiceOrFail().publish(body);
    }

    private SkillPublishService publishServiceOrFail() {
        if (publishService == null) {
            throw SkillException.sourceUnavailable("publish",
                    "发布面未装配（缺少 z.skill.publish-dir / z.skill.install-dir 配置）");
        }
        return publishService;
    }

    private static String text(Object value) {
        return StringUtil.toString(value);
    }

    @DeleteMapping("/uninstall/{id}")
    @BizApi(summary = "uninstall", description = "", tags = { "z-skill" })
    public Map<String, Object> uninstall(@PathVariable("id") @BizParam(name = "id", type = BizField.FieldType.STRING, description = "", position = BizParam.Position.PATH) String id) {
        SkillInstallDto removed = registry.uninstall(id);
        Map<String, Object> resp = new LinkedHashMap<String, Object>();
        resp.put("uninstalled", removed.getSkillId());
        return resp;
    }

    @DeleteMapping("/uninstall")
    @BizApi(summary = "uninstallById", description = "", tags = { "z-skill" })
    public Map<String, Object> uninstallById(@RequestParam("id") @BizParam(name = "id", type = BizField.FieldType.STRING, description = "", position = BizParam.Position.QUERY) String id) {
        return uninstall(id);
    }

    /** 让聚合器重扫全部来源(接了新平台或上游发了新版时用). */
    @PostMapping("/refresh")
    @BizApi(summary = "让聚合器重扫全部来源(接了新平台或上游发了新版时用)", description = "让聚合器重扫全部来源(接了新平台或上游发了新版时用).", tags = { "z-skill" })
    public AggregateReportDto refresh() {
        return PublicSurface.report(aggregator.refresh());
    }

    private static void bump(Map<String, Integer> map, String key) {
        if (key == null) return;
        Integer n = map.get(key);
        map.put(key, n == null ? 1 : n + 1);
    }
}



