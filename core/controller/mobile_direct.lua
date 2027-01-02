-- Outgoing LAN transport shared by the native agent and mobile controllers.
function add_controller_direct_connection(source_dir)
    local lan_dir = path.join(source_dir, "core/lan")
    local common_dir = path.join(source_dir, "core/common")
    add_includedirs(lan_dir, common_dir, path.join(source_dir, "deps/minirtc/src/api"))
    add_packages("asio", "websocketpp", "openssl3", "nlohmann_json")
    add_defines("ASIO_STANDALONE")
    add_files(path.join(lan_dir, "*.cpp"), path.join(common_dir, "private_file.cpp"),
        path.join(source_dir, "core/controller/src/mobile_direct_connection.cpp"))
end

function add_mobile_direct_connection(source_dir)
    add_controller_direct_connection(source_dir)
    local gui_dir = path.join(source_dir, "apps/desktop/src/gui")
    add_includedirs(gui_dir)
    add_files(path.join(gui_dir, "runtime/unlock_exchange.cpp"),
        path.join(source_dir, "core/controller/src/mobile_windows_unlock.cpp"),
        path.join(source_dir, "core/controller/src/mobile_wake.cpp"))
end
