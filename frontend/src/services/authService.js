// Mock tập trung cho Lab05; không dùng làm cơ chế bảo vệ API hoặc dữ liệu.
const mockUser = Object.freeze({ id: 1, username: "admin", fullName: "Quản trị viên Hang Mobile", role: "Admin" });
export const getCurrentUser = () => mockUser;
