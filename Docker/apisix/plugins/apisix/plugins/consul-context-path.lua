local core = require("apisix.core")
local http = require("resty.http")

local plugin_name = "consul-context-path"
local cache = {}
local cache_ttl = 2

local schema = {
    type = "object",
    properties = {
        service_name = { type = "string", minLength = 1 },
        consul_url = { type = "string", default = "http://consul:8500" },
        timeout = { type = "integer", minimum = 100, maximum = 10000, default = 1000 },
        exclude_uris = {
            type = "array",
            items = { type = "string" },
            default = {}
        }
    },
    required = { "service_name" }
}

local _M = {
    version = 0.1,
    priority = 99,
    name = plugin_name,
    schema = schema
}

local function valid_context_path(path)
    if type(path) ~= "string" or path == "" then
        return ""
    end

    if path:sub(1, 1) ~= "/" or path:find("[?#]") or path:find("//", 1, true) then
        return nil
    end

    for segment in path:gmatch("[^/]+") do
        if segment == "." or segment == ".." then
            return nil
        end
    end

    if #path > 1 then
        path = path:gsub("/+$", "")
    end

    return path
end

local function normalize_host(host)
    if type(host) ~= "string" then
        return nil
    end

    return host:gsub("^%[", ""):gsub("%]$", ""):lower()
end

local function load_context_paths(conf)
    local cached = cache[conf.service_name]
    local now = ngx.now()

    if cached and cached.expires_at > now then
        return cached.instances
    end

    local client = http.new()
    client:set_timeout(conf.timeout or 1000)

    local consul_url = conf.consul_url or "http://consul:8500"
    local url = consul_url:gsub("/+$", "")
        .. "/v1/health/service/" .. ngx.escape_uri(conf.service_name)
        .. "?passing=true"

    local response, err = client:request_uri(url, {
        method = "GET",
        headers = { ["Accept"] = "application/json" }
    })

    if not response then
        return nil, "Consul request failed: " .. (err or "unknown error")
    end

    if response.status ~= 200 then
        return nil, "Consul returned HTTP " .. response.status
    end

    local services, decode_err = core.json.decode(response.body)
    if type(services) ~= "table" then
        return nil, "Invalid Consul response: " .. (decode_err or "expected an array")
    end

    local instances = {}

    for _, instance in ipairs(services) do
        local service = instance.Service or {}
        local node = instance.Node or {}
        local host = normalize_host(service.Address)

        if not host or host == "" then
            host = normalize_host(node.Address)
        end

        if host and service.Port then
            -- Consul may return Meta as JSON null when a service has no metadata.
            -- APISIX decodes JSON null to a userdata value, which cannot be indexed.
            local metadata = service.Meta
            if type(metadata) ~= "table" then
                metadata = {}
            end

            local context_path = valid_context_path(metadata.contextPath)

            if context_path == nil then
                return nil, "Invalid contextPath metadata for service " .. conf.service_name
            end

            instances[host .. ":" .. tostring(service.Port)] = context_path
        end
    end

    cache[conf.service_name] = {
        instances = instances,
        expires_at = now + cache_ttl
    }

    return instances
end

function _M.check_schema(conf)
    return core.schema.check(schema, conf)
end

function _M.before_proxy(conf, ctx)
    local uri = ctx.var.uri

    for _, excluded_uri in ipairs(conf.exclude_uris or {}) do
        if uri == excluded_uri then
            return
        end
    end

    local picked_server = ctx.picked_server
    if not picked_server or not picked_server.host or not picked_server.port then
        core.log.error("selected upstream instance is missing for service ", conf.service_name)
        return core.response.exit(503, { message = "Selected service instance is unavailable" })
    end

    local instances, err = load_context_paths(conf)
    if not instances then
        core.log.error("failed to resolve contextPath for ", conf.service_name, ": ", err)
        return core.response.exit(503, { message = "Service discovery metadata is temporarily unavailable" })
    end

    local key = normalize_host(picked_server.host) .. ":" .. tostring(picked_server.port)
    local context_path = instances[key]

    if context_path == nil then
        core.log.error("selected instance ", key, " was not found in Consul service ", conf.service_name)
        return core.response.exit(503, { message = "Selected service instance metadata is unavailable" })
    end

    if context_path == "" then
        return
    end

    local upstream_uri = ctx.var.upstream_uri

    -- APISIX can initialize upstream_uri to "/" for an exact-URI route.
    -- In that case it is not a rewrite target: preserve the original request URI.
    if upstream_uri == nil or upstream_uri == "" or (upstream_uri == "/" and uri ~= "/") then
        upstream_uri = uri
    end

    if upstream_uri == context_path or upstream_uri:sub(1, #context_path + 1) == context_path .. "/" then
        return
    end

    ctx.var.upstream_uri = context_path .. upstream_uri
end

return _M
